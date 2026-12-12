package app.huntersystem.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

/** Single-row table (id = 1) holding the user's profile and settings. */
@Serializable
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val sex: String,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val goal: String,
    val frequencyType: String,
    val daysPerWeek: Int,
    val trainingSetup: String,
    /** Comma-separated exercise ids of up to 3 favourite sports. */
    val favouriteSports: String,
    val trackProtein: Boolean,
    val trackWater: Boolean,
    val trackSleep: Boolean,
    val createdAt: Long,
    /** Own daily protein target in g; 0 = automatic. (Added in DB version 2.) */
    val proteinTargetG: Int = 0,
    /** Own daily water base in ml; 0 = automatic. (Added in DB version 2.) */
    val waterTargetMl: Int = 0,
)

@Serializable
@Entity(tableName = "baseline")
data class BaselineEntity(
    @PrimaryKey val exerciseId: String,
    val reps: Int,
    val holdSeconds: Int,
    val weightKg: Double,
    val recordedAt: Long,
)

@Serializable
@Entity(tableName = "workout_session", indices = [Index("status"), Index("epochDay")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    /** ACTIVE while logging, DONE once finished. */
    val status: String,
    /** Body weight at the time of the session, so old calorie numbers stay stable if weight changes. */
    val bodyWeightKg: Double,
    /** PENDING, DONE or SKIPPED. */
    val warmUpState: String = WARM_UP_PENDING,
    val kcal: Double = 0.0,
    val volumeKg: Double = 0.0,
    /** Local calendar day (days since 1970-01-01) the session started on. */
    val epochDay: Long,
    /** v1.2.0 only: sets held at finish. Replaced by [missedSets] in v1.3.0 and no longer read. */
    val plannedSets: Int = 0,
    /**
     * Sets left unticked when the workout was finished (routines excluded), so the quest knows what wasn't done.
     * Sets added later while editing count as making them up and lower this.
     */
    val missedSets: Int = 0,
) {
    companion object {
        const val ACTIVE = "ACTIVE"
        const val DONE = "DONE"
        const val WARM_UP_PENDING = "PENDING"
        const val WARM_UP_DONE = "DONE"
        const val WARM_UP_SKIPPED = "SKIPPED"
    }
}

@Serializable
@Entity(
    tableName = "session_exercise",
    foreignKeys = [ForeignKey(
        entity = SessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class SessionExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String,
    val position: Int,
)

@Serializable
@Entity(
    tableName = "exercise_set",
    foreignKeys = [ForeignKey(
        entity = SessionExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionExerciseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("sessionExerciseId")],
)
data class SetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionExerciseId: Long,
    val position: Int,
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val durationSec: Int = 0,
    val distanceKm: Double = 0.0,
    val done: Boolean = false,
)

data class SessionExerciseWithSets(
    @Embedded val item: SessionExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionExerciseId")
    val sets: List<SetEntity>,
)

/** Favourite exercise or (from Phase 2) food. */
@Serializable
@Entity(tableName = "favourite", primaryKeys = ["kind", "itemId"])
data class FavouriteEntity(
    val kind: String,
    val itemId: String,
    val addedAt: Long,
) {
    companion object {
        const val EXERCISE = "EXERCISE"
        const val FOOD = "FOOD"
    }
}

@Serializable
@Entity(tableName = "custom_exercise")
data class CustomExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val section: String,
    val primaryMuscle: String,
    val equipment: String,
    val mode: String,
    val met: Double,
    val createdAt: Long,
)

data class ExerciseCount(val exerciseId: String, val sessions: Int)

data class DayExercise(val epochDay: Long, val exerciseId: String)

/** One ticked set with its workout and exercise, for the Hunter stats. */
data class DoneSetRow(
    val exerciseId: String,
    val sessionId: Long,
    val epochDay: Long,
    val startedAt: Long,
    val reps: Int,
    val weightKg: Double,
    val durationSec: Int,
    val distanceKm: Double,
)

data class DayExerciseSetsRow(val epochDay: Long, val exerciseId: String, val sets: Int, val seconds: Int)

/** One finished workout's set counts, for quest progress. */
data class SessionSetsRow(val epochDay: Long, val missedSets: Int, val allSets: Int, val doneSets: Int)

// ---------------------------------------------------------------- Trackers (DB version 2)

/** User changes to bundled foods (same id, new protein value or hidden) and user-created foods. */
@Serializable
@Entity(tableName = "food")
data class FoodEntity(
    @PrimaryKey val id: String,
    val name: String,
    val unit: String,
    val proteinG: Double,
    val custom: Boolean,
    val hidden: Boolean,
    val updatedAt: Long,
)

@Serializable
@Entity(tableName = "food_log", indices = [Index("epochDay")])
data class FoodLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val foodId: String,
    /** Name and protein are copied at logging time, so later edits to a food don't rewrite history. */
    val name: String,
    val servings: Double,
    val proteinG: Double,
    val loggedAt: Long,
)

@Serializable
@Entity(tableName = "water_log", indices = [Index("epochDay")])
data class WaterLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val ml: Int,
    val loggedAt: Long,
)

/** One night's sleep, filed under the day you woke up. Times are minutes after midnight. */
@Serializable
@Entity(tableName = "sleep_log", indices = [Index("epochDay")])
data class SleepLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val bedMin: Int,
    val wakeMin: Int,
    val loggedAt: Long,
)

/**
 * Weekly roll-up kept after detailed logs older than the retention window are deleted.
 * [weekStart] is the epoch day of that week's Monday. [exerciseCounts] is JSON: exercise id -> sessions.
 */
@Serializable
@Entity(tableName = "weekly_summary")
data class WeeklySummaryEntity(
    @PrimaryKey val weekStart: Long,
    val workouts: Int,
    val workoutDays: Int,
    val kcal: Double,
    val volumeKg: Double,
    val reps: Int,
    val cardioSec: Int,
    val distanceKm: Double,
    val exerciseCounts: String,
    val proteinTotalG: Double,
    val proteinDays: Int,
    val waterTotalMl: Int,
    val waterDays: Int,
    val sleepTotalMin: Int,
    val sleepNights: Int,
    val sleepGoodNights: Int,
    /** Hunter Rank XP earned that week, kept so the total never shrinks after the detail is deleted. (DB version 3.) */
    val xp: Int = 0,
)

data class DayAmount(val epochDay: Long, val amount: Double)

// ---------------------------------------------------------------- Hunter Rank (DB version 3)

/** A rival you added in the app (the built-in roster is in assets/rivals.json). */
@Serializable
@Entity(tableName = "custom_rival")
data class CustomRivalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startXp: Int,
    val xpPerWeek: Int,
    val color: String,
    val createdAt: Long,
)

/** Small key-value settings, e.g. the rank and rivals you last saw (for "system messages"). */
@Serializable
@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

data class DayWorkouts(val epochDay: Long, val workouts: Int, val kcal: Double)

// ---------------------------------------------------------------- Progress & records (DB version 4)

@Serializable
@Entity(tableName = "body_weight", indices = [Index("epochDay")])
data class BodyWeightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val kg: Double,
    val loggedAt: Long,
)

/** All-time bests per exercise from workouts already rolled up into weekly summaries (older than 12 months). */
@Serializable
@Entity(tableName = "exercise_record")
data class ExerciseRecordEntity(
    @PrimaryKey val exerciseId: String,
    val heaviestKg: Double,
    val e1rmKg: Double,
    val mostReps: Int,
    val longestHoldSec: Int,
    val longestDurationSec: Int,
    val longestDistanceKm: Double,
)

data class SetHistoryRow(
    val sessionId: Long,
    val epochDay: Long,
    val startedAt: Long,
    val reps: Int,
    val weightKg: Double,
    val durationSec: Int,
    val distanceKm: Double,
)

data class ExerciseDone(val exerciseId: String, val sessions: Int, val lastDay: Long)
