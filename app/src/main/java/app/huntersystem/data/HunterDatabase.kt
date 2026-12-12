package app.huntersystem.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProfileEntity::class,
        BaselineEntity::class,
        SessionEntity::class,
        SessionExerciseEntity::class,
        SetEntity::class,
        FavouriteEntity::class,
        CustomExerciseEntity::class,
        FoodEntity::class,
        FoodLogEntity::class,
        WaterLogEntity::class,
        SleepLogEntity::class,
        WeeklySummaryEntity::class,
        CustomRivalEntity::class,
        MetaEntity::class,
        BodyWeightEntity::class,
        ExerciseRecordEntity::class,
    ],
    version = HunterDatabase.VERSION,
    exportSchema = true,
)
abstract class HunterDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun extrasDao(): ExerciseExtrasDao
    abstract fun trackerDao(): TrackerDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun rankDao(): RankDao
    abstract fun progressDao(): ProgressDao

    companion object {
        const val FILE_NAME = "hunter.db"
        const val VERSION = 6

        /** v1 -> v2: protein/water target overrides, tracker tables and weekly summaries. Keeps all existing data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `proteinTargetG` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `profile` ADD COLUMN `waterTargetMl` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `food` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, " +
                        "`proteinG` REAL NOT NULL, `custom` INTEGER NOT NULL, `hidden` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `food_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
                        "`foodId` TEXT NOT NULL, `name` TEXT NOT NULL, `servings` REAL NOT NULL, `proteinG` REAL NOT NULL, `loggedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_food_log_epochDay` ON `food_log` (`epochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `water_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
                        "`ml` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_log_epochDay` ON `water_log` (`epochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sleep_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
                        "`bedMin` INTEGER NOT NULL, `wakeMin` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sleep_log_epochDay` ON `sleep_log` (`epochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `weekly_summary` (`weekStart` INTEGER NOT NULL, `workouts` INTEGER NOT NULL, " +
                        "`workoutDays` INTEGER NOT NULL, `kcal` REAL NOT NULL, `volumeKg` REAL NOT NULL, `reps` INTEGER NOT NULL, " +
                        "`cardioSec` INTEGER NOT NULL, `distanceKm` REAL NOT NULL, `exerciseCounts` TEXT NOT NULL, " +
                        "`proteinTotalG` REAL NOT NULL, `proteinDays` INTEGER NOT NULL, `waterTotalMl` INTEGER NOT NULL, " +
                        "`waterDays` INTEGER NOT NULL, `sleepTotalMin` INTEGER NOT NULL, `sleepNights` INTEGER NOT NULL, " +
                        "`sleepGoodNights` INTEGER NOT NULL, PRIMARY KEY(`weekStart`))"
                )
            }
        }

        /** v2 -> v3: Hunter Rank (custom rivals, settings, XP kept in weekly summaries). Keeps all existing data. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `weekly_summary` ADD COLUMN `xp` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_rival` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                        "`startXp` INTEGER NOT NULL, `xpPerWeek` INTEGER NOT NULL, `color` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE TABLE IF NOT EXISTS `meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
            }
        }

        /** v3 -> v4: body-weight log and archived all-time exercise bests. Keeps all existing data. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `body_weight` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `epochDay` INTEGER NOT NULL, " +
                        "`kg` REAL NOT NULL, `loggedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_weight_epochDay` ON `body_weight` (`epochDay`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exercise_record` (`exerciseId` TEXT NOT NULL, `heaviestKg` REAL NOT NULL, `e1rmKg` REAL NOT NULL, " +
                        "`mostReps` INTEGER NOT NULL, `longestHoldSec` INTEGER NOT NULL, `longestDurationSec` INTEGER NOT NULL, " +
                        "`longestDistanceKm` REAL NOT NULL, PRIMARY KEY(`exerciseId`))"
                )
            }
        }

        /** v4 -> v5: remember how many sets a workout held at finish, so a half-done quest isn't shown as cleared. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `plannedSets` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * v5 -> v6: track sets left undone instead of sets planned, so deleting or adding sets while editing moves the
         * quest the right way. Existing workouts: missed = planned at finish - sets kept (routines excluded).
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_session` ADD COLUMN `missedSets` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE `workout_session` SET `missedSets` = MAX(0, `plannedSets` - (SELECT COUNT(*) FROM `exercise_set` es " +
                        "JOIN `session_exercise` se ON se.id = es.sessionExerciseId " +
                        "WHERE se.sessionId = `workout_session`.id AND se.exerciseId NOT LIKE 'routine%')) WHERE `plannedSets` > 0"
                )
            }
        }

        fun create(context: Context): HunterDatabase =
            Room.databaseBuilder(context, HunterDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}
