package app.huntersystem.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProfileEntity::class,
        BaselineEntity::class,
        SessionEntity::class,
        SessionExerciseEntity::class,
        SetEntity::class,
        FavouriteEntity::class,
        CustomExerciseEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class HunterDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun extrasDao(): ExerciseExtrasDao

    companion object {
        const val FILE_NAME = "hunter.db"

        fun create(context: Context): HunterDatabase =
            Room.databaseBuilder(context, HunterDatabase::class.java, FILE_NAME).build()
    }
}
