package app.huntersystem.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Single-row table (id = 1) holding the user's profile and settings. */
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
)

@Entity(tableName = "baseline")
data class BaselineEntity(
    @PrimaryKey val exerciseId: String,
    val reps: Int,
    val holdSeconds: Int,
    val weightKg: Double,
    val recordedAt: Long,
)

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
) {
    companion object {
        const val ACTIVE = "ACTIVE"
        const val DONE = "DONE"
        const val WARM_UP_PENDING = "PENDING"
        const val WARM_UP_DONE = "DONE"
        const val WARM_UP_SKIPPED = "SKIPPED"
    }
}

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
