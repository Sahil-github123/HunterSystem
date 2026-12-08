package app.huntersystem.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("SELECT * FROM baseline")
    fun observeBaselines(): Flow<List<BaselineEntity>>

    @Query("SELECT * FROM baseline")
    suspend fun getBaselines(): List<BaselineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBaselines(items: List<BaselineEntity>)
}

@Dao
abstract class WorkoutDao {
    @Query("SELECT * FROM workout_session WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    abstract fun observeActive(): Flow<SessionEntity?>

    @Query("SELECT * FROM workout_session WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    abstract suspend fun getActive(): SessionEntity?

    @Query("SELECT * FROM workout_session WHERE id = :id")
    abstract suspend fun getSession(id: Long): SessionEntity?

    @Query("SELECT * FROM workout_session WHERE id = :id")
    abstract fun observeSession(id: Long): Flow<SessionEntity?>

    @Insert
    abstract suspend fun insertSession(session: SessionEntity): Long

    @Update
    abstract suspend fun updateSession(session: SessionEntity)

    @Transaction
    @Query("SELECT * FROM session_exercise WHERE sessionId = :sessionId ORDER BY position")
    abstract fun observeItems(sessionId: Long): Flow<List<SessionExerciseWithSets>>

    @Transaction
    @Query("SELECT * FROM session_exercise WHERE sessionId = :sessionId ORDER BY position")
    abstract suspend fun getItems(sessionId: Long): List<SessionExerciseWithSets>

    @Query("SELECT COALESCE(MAX(position), -1) FROM session_exercise WHERE sessionId = :sessionId")
    abstract suspend fun maxItemPosition(sessionId: Long): Int

    @Insert
    abstract suspend fun insertItem(item: SessionExerciseEntity): Long

    @Query("DELETE FROM exercise_set WHERE sessionExerciseId = :itemId")
    abstract suspend fun deleteSetsOfItem(itemId: Long)

    @Query("DELETE FROM session_exercise WHERE id = :itemId")
    abstract suspend fun deleteItemRow(itemId: Long)

    @Transaction
    open suspend fun deleteItem(itemId: Long) {
        deleteSetsOfItem(itemId)
        deleteItemRow(itemId)
    }

    @Query("SELECT * FROM exercise_set WHERE sessionExerciseId = :itemId ORDER BY position")
    abstract suspend fun getSets(itemId: Long): List<SetEntity>

    @Insert
    abstract suspend fun insertSet(set: SetEntity): Long

    @Update
    abstract suspend fun updateSet(set: SetEntity)

    @Query("DELETE FROM exercise_set WHERE id = :setId")
    abstract suspend fun deleteSet(setId: Long)

    @Query("DELETE FROM exercise_set WHERE done = 0 AND sessionExerciseId IN (SELECT id FROM session_exercise WHERE sessionId = :sessionId)")
    abstract suspend fun deleteUndoneSets(sessionId: Long)

    @Query("DELETE FROM session_exercise WHERE sessionId = :sessionId AND id NOT IN (SELECT DISTINCT sessionExerciseId FROM exercise_set)")
    abstract suspend fun deleteEmptyItems(sessionId: Long)

    @Query("DELETE FROM exercise_set WHERE sessionExerciseId IN (SELECT id FROM session_exercise WHERE sessionId = :sessionId)")
    abstract suspend fun deleteSetsOfSession(sessionId: Long)

    @Query("DELETE FROM session_exercise WHERE sessionId = :sessionId")
    abstract suspend fun deleteItemsOfSession(sessionId: Long)

    @Query("DELETE FROM workout_session WHERE id = :sessionId")
    abstract suspend fun deleteSessionRow(sessionId: Long)

    @Transaction
    open suspend fun deleteSession(sessionId: Long) {
        deleteSetsOfSession(sessionId)
        deleteItemsOfSession(sessionId)
        deleteSessionRow(sessionId)
    }

    @Query("SELECT * FROM workout_session WHERE status = 'DONE' ORDER BY startedAt DESC LIMIT :limit")
    abstract fun observeFinished(limit: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM workout_session WHERE status = 'DONE' AND startedAt >= :fromMillis ORDER BY startedAt DESC")
    abstract fun observeFinishedSince(fromMillis: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM workout_session WHERE status = 'DONE' AND epochDay = :epochDay ORDER BY startedAt")
    abstract fun observeFinishedOnDay(epochDay: Long): Flow<List<SessionEntity>>

    @Query("SELECT DISTINCT epochDay FROM workout_session WHERE status = 'DONE'")
    abstract fun observeWorkoutDays(): Flow<List<Long>>

    @Query(
        """
        SELECT se.exerciseId AS exerciseId, COUNT(DISTINCT se.sessionId) AS sessions
        FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND s.startedAt >= :fromMillis
        GROUP BY se.exerciseId
        """
    )
    abstract fun observeExerciseCounts(fromMillis: Long): Flow<List<ExerciseCount>>

    @Query("SELECT COUNT(*) FROM session_exercise WHERE sessionId = :sessionId")
    abstract suspend fun countItems(sessionId: Long): Int

    /** Done sets from the most recent finished session that included this exercise. */
    @Query(
        """
        SELECT es.* FROM exercise_set es
        WHERE es.done = 1 AND es.sessionExerciseId = (
            SELECT se.id FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId
            WHERE se.exerciseId = :exerciseId AND s.status = 'DONE'
            ORDER BY s.startedAt DESC LIMIT 1
        )
        ORDER BY es.position
        """
    )
    abstract suspend fun lastDoneSets(exerciseId: String): List<SetEntity>
}

@Dao
interface ExerciseExtrasDao {
    @Query("SELECT * FROM favourite WHERE kind = :kind ORDER BY addedAt DESC")
    fun observeFavourites(kind: String): Flow<List<FavouriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavourite(fav: FavouriteEntity)

    @Query("DELETE FROM favourite WHERE kind = :kind AND itemId = :itemId")
    suspend fun removeFavourite(kind: String, itemId: String)

    @Query("SELECT * FROM custom_exercise ORDER BY name")
    fun observeCustomExercises(): Flow<List<CustomExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomExercise(e: CustomExerciseEntity)
}
