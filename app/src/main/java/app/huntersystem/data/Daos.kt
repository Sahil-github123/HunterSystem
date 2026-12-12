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

    /** (day, exercise) pairs from finished workouts since [fromDay]: feeds the recommender's rotation and picks. */
    @Query(
        """
        SELECT s.epochDay AS epochDay, se.exerciseId AS exerciseId
        FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND s.epochDay >= :fromDay
        """
    )
    abstract fun observeDayExercises(fromDay: Long): Flow<List<DayExercise>>

    /** Missed, present and ticked sets of each finished workout since [fromDay] (routines excluded). */
    @Query(
        """
        SELECT s.epochDay AS epochDay, s.missedSets AS missedSets,
            (SELECT COUNT(*) FROM exercise_set es JOIN session_exercise se ON se.id = es.sessionExerciseId
             WHERE se.sessionId = s.id AND se.exerciseId NOT LIKE 'routine%') AS allSets,
            (SELECT COUNT(*) FROM exercise_set es JOIN session_exercise se ON se.id = es.sessionExerciseId
             WHERE se.sessionId = s.id AND es.done = 1 AND se.exerciseId NOT LIKE 'routine%') AS doneSets
        FROM workout_session s
        WHERE s.status = 'DONE' AND s.epochDay >= :fromDay
        """
    )
    abstract fun observeSessionSets(fromDay: Long): Flow<List<SessionSetsRow>>

    /** Every set in a workout, ticked or not, routines excluded. */
    @Query(
        """
        SELECT COUNT(*) FROM exercise_set es JOIN session_exercise se ON se.id = es.sessionExerciseId
        WHERE se.sessionId = :sessionId AND se.exerciseId NOT LIKE 'routine%'
        """
    )
    abstract suspend fun countAllSets(sessionId: Long): Int

    @Query("SELECT COUNT(*) > 0 FROM session_exercise WHERE id = :itemId AND exerciseId LIKE 'routine%'")
    abstract suspend fun isRoutineItem(itemId: Long): Boolean

    /** Ticked sets in a workout, routines excluded. */
    @Query(
        """
        SELECT COUNT(*) FROM exercise_set es JOIN session_exercise se ON se.id = es.sessionExerciseId
        WHERE se.sessionId = :sessionId AND es.done = 1 AND se.exerciseId NOT LIKE 'routine%'
        """
    )
    abstract suspend fun countDoneSets(sessionId: Long): Int

    // ---- Recap
    @Query("SELECT * FROM workout_session WHERE status = 'DONE' AND epochDay BETWEEN :from AND :to")
    abstract suspend fun finishedBetween(from: Long, to: Long): List<SessionEntity>

    @Query(
        """
        SELECT s.epochDay AS epochDay, se.exerciseId AS exerciseId
        FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND s.epochDay BETWEEN :from AND :to
        """
    )
    abstract suspend fun dayExercisesBetween(from: Long, to: Long): List<DayExercise>

    @Query(
        """
        SELECT COALESCE(SUM(es.distanceKm), 0) FROM exercise_set es
        JOIN session_exercise se ON se.id = es.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND es.done = 1 AND s.epochDay BETWEEN :from AND :to
        """
    )
    abstract suspend fun distanceBetween(from: Long, to: Long): Double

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

@Dao
interface TrackerDao {
    @Query("SELECT * FROM food")
    fun observeFoods(): Flow<List<FoodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFood(food: FoodEntity)

    @Query("SELECT * FROM food WHERE id = :id")
    suspend fun getFood(id: String): FoodEntity?

    @Query("SELECT * FROM food_log WHERE epochDay = :day ORDER BY loggedAt")
    fun observeFoodLog(day: Long): Flow<List<FoodLogEntity>>

    @Insert
    suspend fun insertFoodLog(e: FoodLogEntity): Long

    @Query("DELETE FROM food_log WHERE id = :id")
    suspend fun deleteFoodLog(id: Long)

    @Query("SELECT foodId FROM food_log WHERE epochDay >= :fromDay GROUP BY foodId ORDER BY COUNT(*) DESC LIMIT 8")
    fun observeFrequentFoodIds(fromDay: Long): Flow<List<String>>

    @Query("SELECT epochDay, SUM(proteinG) AS amount FROM food_log GROUP BY epochDay")
    fun observeProteinByDay(): Flow<List<DayAmount>>

    @Query("SELECT * FROM water_log WHERE epochDay = :day ORDER BY loggedAt")
    fun observeWaterLog(day: Long): Flow<List<WaterLogEntity>>

    @Insert
    suspend fun insertWater(e: WaterLogEntity): Long

    @Query("DELETE FROM water_log WHERE id = :id")
    suspend fun deleteWater(id: Long)

    @Query("SELECT epochDay, SUM(ml) AS amount FROM water_log GROUP BY epochDay")
    fun observeWaterByDay(): Flow<List<DayAmount>>

    @Query("SELECT * FROM sleep_log WHERE epochDay = :day ORDER BY loggedAt DESC LIMIT 1")
    fun observeSleep(day: Long): Flow<SleepLogEntity?>

    @Query("DELETE FROM sleep_log WHERE epochDay = :day")
    suspend fun deleteSleepForDay(day: Long)

    @Insert
    suspend fun insertSleep(e: SleepLogEntity): Long

    @Query("SELECT DISTINCT epochDay FROM sleep_log")
    fun observeSleepDays(): Flow<List<Long>>
}

/** Whole-database jobs: backup export/import, delete-all and the 12-month roll-up. */
@Dao
abstract class MaintenanceDao {
    // ---------------------------------------------------------------- read everything (export)
    @Query("SELECT * FROM profile") abstract suspend fun allProfiles(): List<ProfileEntity>
    @Query("SELECT * FROM baseline") abstract suspend fun allBaselines(): List<BaselineEntity>
    @Query("SELECT * FROM workout_session") abstract suspend fun allSessions(): List<SessionEntity>
    @Query("SELECT * FROM session_exercise") abstract suspend fun allItems(): List<SessionExerciseEntity>
    @Query("SELECT * FROM exercise_set") abstract suspend fun allSets(): List<SetEntity>
    @Query("SELECT * FROM favourite") abstract suspend fun allFavourites(): List<FavouriteEntity>
    @Query("SELECT * FROM custom_exercise") abstract suspend fun allCustomExercises(): List<CustomExerciseEntity>
    @Query("SELECT * FROM food") abstract suspend fun allFoods(): List<FoodEntity>
    @Query("SELECT * FROM food_log") abstract suspend fun allFoodLog(): List<FoodLogEntity>
    @Query("SELECT * FROM water_log") abstract suspend fun allWater(): List<WaterLogEntity>
    @Query("SELECT * FROM sleep_log") abstract suspend fun allSleep(): List<SleepLogEntity>
    @Query("SELECT * FROM weekly_summary ORDER BY weekStart") abstract suspend fun allSummaries(): List<WeeklySummaryEntity>
    @Query("SELECT * FROM custom_rival") abstract suspend fun allCustomRivals(): List<CustomRivalEntity>
    @Query("SELECT * FROM meta") abstract suspend fun allMeta(): List<MetaEntity>
    @Query("SELECT * FROM body_weight") abstract suspend fun allWeights(): List<BodyWeightEntity>
    @Query("SELECT * FROM exercise_record") abstract suspend fun allRecords(): List<ExerciseRecordEntity>

    @Transaction
    open suspend fun snapshot(exportedAt: Long, dbVersion: Int): BackupFile = BackupFile(
        exportedAt = exportedAt,
        dbVersion = dbVersion,
        profile = allProfiles(),
        baselines = allBaselines(),
        sessions = allSessions(),
        sessionExercises = allItems(),
        sets = allSets(),
        favourites = allFavourites(),
        customExercises = allCustomExercises(),
        foods = allFoods(),
        foodLog = allFoodLog(),
        water = allWater(),
        sleep = allSleep(),
        weeklySummaries = allSummaries(),
        customRivals = allCustomRivals(),
        meta = allMeta(),
        bodyWeights = allWeights(),
        exerciseRecords = allRecords(),
    )

    // ---------------------------------------------------------------- insert (import)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertProfiles(e: List<ProfileEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertBaselines(e: List<BaselineEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertSessions(e: List<SessionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertItems(e: List<SessionExerciseEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertSets(e: List<SetEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertFavourites(e: List<FavouriteEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertCustomExercises(e: List<CustomExerciseEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertFoods(e: List<FoodEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertFoodLog(e: List<FoodLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertWater(e: List<WaterLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertSleep(e: List<SleepLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertSummaries(e: List<WeeklySummaryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertCustomRivals(e: List<CustomRivalEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertMeta(e: List<MetaEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertWeights(e: List<BodyWeightEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertRecords(e: List<ExerciseRecordEntity>)

    // ---------------------------------------------------------------- delete everything
    @Query("DELETE FROM exercise_set") abstract suspend fun clearSets()
    @Query("DELETE FROM session_exercise") abstract suspend fun clearItems()
    @Query("DELETE FROM workout_session") abstract suspend fun clearSessions()
    @Query("DELETE FROM baseline") abstract suspend fun clearBaselines()
    @Query("DELETE FROM profile") abstract suspend fun clearProfile()
    @Query("DELETE FROM favourite") abstract suspend fun clearFavourites()
    @Query("DELETE FROM custom_exercise") abstract suspend fun clearCustomExercises()
    @Query("DELETE FROM food") abstract suspend fun clearFoods()
    @Query("DELETE FROM food_log") abstract suspend fun clearFoodLog()
    @Query("DELETE FROM water_log") abstract suspend fun clearWater()
    @Query("DELETE FROM sleep_log") abstract suspend fun clearSleep()
    @Query("DELETE FROM weekly_summary") abstract suspend fun clearSummaries()
    @Query("DELETE FROM custom_rival") abstract suspend fun clearCustomRivals()
    @Query("DELETE FROM meta") abstract suspend fun clearMeta()
    @Query("DELETE FROM body_weight") abstract suspend fun clearWeights()
    @Query("DELETE FROM exercise_record") abstract suspend fun clearRecords()

    @Transaction
    open suspend fun deleteEverything() {
        // Children before parents, so foreign keys are never violated.
        clearSets()
        clearItems()
        clearSessions()
        clearBaselines()
        clearProfile()
        clearFavourites()
        clearCustomExercises()
        clearFoods()
        clearFoodLog()
        clearWater()
        clearSleep()
        clearSummaries()
        clearCustomRivals()
        clearMeta()
        clearWeights()
        clearRecords()
    }

    /** All-or-nothing: if any row fails (e.g. a broken file), the transaction rolls back and nothing changes. */
    @Transaction
    open suspend fun replaceEverything(b: BackupFile) {
        deleteEverything()
        insertProfiles(b.profile)
        insertBaselines(b.baselines)
        insertSessions(b.sessions)
        insertItems(b.sessionExercises)
        insertSets(b.sets)
        insertFavourites(b.favourites)
        insertCustomExercises(b.customExercises)
        insertFoods(b.foods)
        insertFoodLog(b.foodLog)
        insertWater(b.water)
        insertSleep(b.sleep)
        upsertSummaries(b.weeklySummaries)
        insertCustomRivals(b.customRivals)
        insertMeta(b.meta)
        insertWeights(b.bodyWeights)
        upsertRecords(b.exerciseRecords)
    }

    // ---------------------------------------------------------------- 12-month roll-up
    @Query("SELECT * FROM workout_session WHERE status = 'DONE' AND epochDay < :cutoff")
    abstract suspend fun oldSessions(cutoff: Long): List<SessionEntity>

    @Transaction
    @Query(
        "SELECT * FROM session_exercise WHERE sessionId IN " +
            "(SELECT id FROM workout_session WHERE status = 'DONE' AND epochDay < :cutoff)"
    )
    abstract suspend fun oldItems(cutoff: Long): List<SessionExerciseWithSets>

    @Query("SELECT * FROM food_log WHERE epochDay < :cutoff") abstract suspend fun oldFoodLog(cutoff: Long): List<FoodLogEntity>
    @Query("SELECT * FROM water_log WHERE epochDay < :cutoff") abstract suspend fun oldWater(cutoff: Long): List<WaterLogEntity>
    @Query("SELECT * FROM sleep_log WHERE epochDay < :cutoff") abstract suspend fun oldSleep(cutoff: Long): List<SleepLogEntity>

    @Query("SELECT * FROM exercise_record WHERE exerciseId IN (:ids)")
    abstract suspend fun recordsFor(ids: List<String>): List<ExerciseRecordEntity>

    @Query("SELECT * FROM weekly_summary WHERE weekStart IN (:weeks)")
    abstract suspend fun summariesFor(weeks: List<Long>): List<WeeklySummaryEntity>

    @Query(
        "DELETE FROM exercise_set WHERE sessionExerciseId IN (SELECT se.id FROM session_exercise se " +
            "JOIN workout_session s ON s.id = se.sessionId WHERE s.status = 'DONE' AND s.epochDay < :cutoff)"
    )
    abstract suspend fun deleteOldSets(cutoff: Long)

    @Query(
        "DELETE FROM session_exercise WHERE sessionId IN " +
            "(SELECT id FROM workout_session WHERE status = 'DONE' AND epochDay < :cutoff)"
    )
    abstract suspend fun deleteOldItems(cutoff: Long)

    @Query("DELETE FROM workout_session WHERE status = 'DONE' AND epochDay < :cutoff") abstract suspend fun deleteOldSessions(cutoff: Long)
    @Query("DELETE FROM food_log WHERE epochDay < :cutoff") abstract suspend fun deleteOldFoodLog(cutoff: Long)
    @Query("DELETE FROM water_log WHERE epochDay < :cutoff") abstract suspend fun deleteOldWater(cutoff: Long)
    @Query("DELETE FROM sleep_log WHERE epochDay < :cutoff") abstract suspend fun deleteOldSleep(cutoff: Long)

    /** Saves the week summaries and deletes the detail they replace, in one transaction. */
    @Transaction
    open suspend fun applyRollUp(cutoff: Long, summaries: List<WeeklySummaryEntity>, records: List<ExerciseRecordEntity>) {
        upsertSummaries(summaries)
        upsertRecords(records)
        deleteOldSets(cutoff)
        deleteOldItems(cutoff)
        deleteOldSessions(cutoff)
        deleteOldFoodLog(cutoff)
        deleteOldWater(cutoff)
        deleteOldSleep(cutoff)
    }

    @Query("SELECT * FROM weekly_summary ORDER BY weekStart")
    abstract fun observeSummaries(): Flow<List<WeeklySummaryEntity>>
}

@Dao
interface RankDao {
    @Query("SELECT epochDay, COUNT(*) AS workouts, SUM(kcal) AS kcal FROM workout_session WHERE status = 'DONE' GROUP BY epochDay")
    fun observeWorkoutsByDay(): Flow<List<DayWorkouts>>

    /** Ticked sets and seconds per day and exercise, for System challenges. */
    @Query(
        """
        SELECT s.epochDay AS epochDay, se.exerciseId AS exerciseId, COUNT(*) AS sets, COALESCE(SUM(es.durationSec), 0) AS seconds
        FROM exercise_set es
        JOIN session_exercise se ON se.id = es.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND es.done = 1
        GROUP BY s.epochDay, se.exerciseId
        """
    )
    fun observeDayExerciseSets(): Flow<List<DayExerciseSetsRow>>

    @Query("SELECT * FROM sleep_log ORDER BY loggedAt")
    fun observeAllSleep(): Flow<List<SleepLogEntity>>

    @Query("SELECT COALESCE(SUM(xp), 0) FROM weekly_summary")
    fun observeArchivedXp(): Flow<Int>

    @Query("SELECT * FROM custom_rival ORDER BY createdAt")
    fun observeCustomRivals(): Flow<List<CustomRivalEntity>>

    @Insert
    suspend fun insertCustomRival(r: CustomRivalEntity): Long

    @Query("DELETE FROM custom_rival WHERE id = :id")
    suspend fun deleteCustomRival(id: Long)

    @Query("SELECT * FROM meta")
    fun observeMeta(): Flow<List<MetaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(items: List<MetaEntity>)
}

@Dao
interface ProgressDao {
    /** Every ticked set from every finished workout, oldest first: feeds the Hunter stats. */
    @Query(
        """
        SELECT se.exerciseId AS exerciseId, s.id AS sessionId, s.epochDay AS epochDay, s.startedAt AS startedAt,
            es.reps AS reps, es.weightKg AS weightKg, es.durationSec AS durationSec, es.distanceKm AS distanceKm
        FROM exercise_set es
        JOIN session_exercise se ON se.id = es.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE' AND es.done = 1
        ORDER BY s.startedAt, es.position
        """
    )
    fun observeAllDoneSets(): Flow<List<DoneSetRow>>

    /** Every done set of one exercise from finished workouts, oldest first. */
    @Query(
        """
        SELECT s.id AS sessionId, s.epochDay AS epochDay, s.startedAt AS startedAt,
               es.reps AS reps, es.weightKg AS weightKg, es.durationSec AS durationSec, es.distanceKm AS distanceKm
        FROM exercise_set es
        JOIN session_exercise se ON se.id = es.sessionExerciseId
        JOIN workout_session s ON s.id = se.sessionId
        WHERE se.exerciseId = :exerciseId AND s.status = 'DONE' AND es.done = 1
        ORDER BY s.startedAt, es.position
        """
    )
    fun observeSets(exerciseId: String): Flow<List<SetHistoryRow>>

    @Query(
        """
        SELECT se.exerciseId AS exerciseId, COUNT(DISTINCT se.sessionId) AS sessions, MAX(s.epochDay) AS lastDay
        FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId
        WHERE s.status = 'DONE'
        GROUP BY se.exerciseId
        ORDER BY lastDay DESC
        """
    )
    fun observeExercisesDone(): Flow<List<ExerciseDone>>

    @Query("SELECT * FROM body_weight ORDER BY epochDay, loggedAt")
    fun observeWeights(): Flow<List<BodyWeightEntity>>

    @Insert
    suspend fun insertWeight(e: BodyWeightEntity): Long

    @Query("DELETE FROM body_weight WHERE epochDay = :day")
    suspend fun deleteWeightOn(day: Long)

    @Query("DELETE FROM body_weight WHERE id = :id")
    suspend fun deleteWeight(id: Long)

    @Query("SELECT * FROM exercise_record")
    fun observeRecords(): Flow<List<ExerciseRecordEntity>>
}
