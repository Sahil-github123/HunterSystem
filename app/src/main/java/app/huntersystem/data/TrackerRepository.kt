package app.huntersystem.data

import android.content.Context
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.Food
import app.huntersystem.domain.FoodLibraryFile
import app.huntersystem.domain.Profile
import app.huntersystem.domain.SleepResult
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.Targets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Profile plus the user's own target overrides (0 = automatic). */
data class TargetSettings(val profile: Profile, val proteinOverrideG: Int, val waterOverrideMl: Int)

data class ProteinDay(val entries: List<FoodLogEntity>, val targetG: Int) {
    val totalG: Double get() = entries.sumOf { it.proteinG }
}

data class WaterDay(val entries: List<WaterLogEntity>, val targetMl: Int) {
    val totalMl: Int get() = entries.sumOf { it.ml }
}

data class SleepDay(val entry: SleepLogEntity?) {
    val result: SleepResult? get() = entry?.let { SleepRules.rate(it.bedMin, it.wakeMin) }
}

class TrackerRepository(
    private val context: Context,
    private val dao: TrackerDao,
    private val extras: ExerciseExtrasDao,
    private val profileDao: ProfileDao,
    private val workouts: WorkoutRepository,
) {
    private val loadLock = Mutex()
    private var bundled: List<Food>? = null

    private suspend fun bundledFoods(): List<Food> = loadLock.withLock {
        bundled ?: withContext(Dispatchers.IO) {
            val text = context.assets.open("foods.json").bufferedReader().use { it.readText() }
            ExerciseLibrary.json.decodeFromString(FoodLibraryFile.serializer(), text).foods
        }.also { bundled = it }
    }

    /** Bundled foods with the user's protein overrides applied, plus custom foods. Hidden foods are left out. */
    val foods: Flow<List<Food>> = combine(flow { emit(bundledFoods()) }, dao.observeFoods()) { base, rows ->
        val byId = rows.associateBy { it.id }
        val merged = base.mapNotNull { f ->
            val o = byId[f.id]
            when {
                o == null -> f
                o.hidden -> null
                else -> f.copy(proteinG = o.proteinG)
            }
        }
        merged + rows.filter { it.custom && !it.hidden }.map { Food(it.id, it.name, it.unit, it.proteinG, custom = true) }
    }

    val favouriteFoodIds: Flow<Set<String>> =
        extras.observeFavourites(FavouriteEntity.FOOD).map { list -> list.map { it.itemId }.toSet() }

    val frequentFoodIds: Flow<List<String>> = dao.observeFrequentFoodIds(WorkoutRepository.today() - 30)

    val targets: Flow<TargetSettings?> = profileDao.observe().map { e ->
        e?.let { TargetSettings(ProfileRepository.toDomain(it), it.proteinTargetG, it.waterTargetMl) }
    }

    // ---- protein

    fun protein(day: Long): Flow<ProteinDay> = combine(dao.observeFoodLog(day), targets) { entries, t ->
        ProteinDay(entries, t?.let { Targets.proteinG(it.profile, it.proteinOverrideG) } ?: 0)
    }

    suspend fun logFood(day: Long, food: Food, servings: Double = 1.0) {
        dao.insertFoodLog(
            FoodLogEntity(
                epochDay = day, foodId = food.id, name = food.name, servings = servings,
                proteinG = food.proteinG * servings, loggedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteFoodLog(id: Long) = dao.deleteFoodLog(id)

    suspend fun setFoodProtein(food: Food, proteinG: Double) {
        dao.upsertFood(FoodEntity(food.id, food.name, food.unit, proteinG, food.custom, false, System.currentTimeMillis()))
    }

    suspend fun addCustomFood(name: String, unit: String, proteinG: Double) {
        val id = "custom_food_" + System.currentTimeMillis()
        dao.upsertFood(FoodEntity(id, name.trim(), unit.trim().ifBlank { "serving" }, proteinG, true, false, System.currentTimeMillis()))
    }

    /** Hides a food from the quick-pick list. Past log entries keep their copied values. */
    suspend fun hideFood(food: Food) {
        dao.upsertFood(FoodEntity(food.id, food.name, food.unit, food.proteinG, food.custom, true, System.currentTimeMillis()))
    }

    suspend fun setFoodFavourite(foodId: String, favourite: Boolean) {
        if (favourite) extras.addFavourite(FavouriteEntity(FavouriteEntity.FOOD, foodId, System.currentTimeMillis()))
        else extras.removeFavourite(FavouriteEntity.FOOD, foodId)
    }

    suspend fun setProteinTarget(grams: Int) {
        profileDao.get()?.let { profileDao.upsert(it.copy(proteinTargetG = grams.coerceAtLeast(0))) }
    }

    // ---- water

    fun water(day: Long): Flow<WaterDay> =
        combine(dao.observeWaterLog(day), targets, workouts.finishedOnDay(day)) { entries, t, sessions ->
            WaterDay(entries, t?.let { Targets.waterMl(it.profile, sessions.isNotEmpty(), it.waterOverrideMl) } ?: 0)
        }

    suspend fun logWater(day: Long, ml: Int) {
        if (ml > 0) dao.insertWater(WaterLogEntity(epochDay = day, ml = ml, loggedAt = System.currentTimeMillis()))
    }

    suspend fun deleteWater(id: Long) = dao.deleteWater(id)

    suspend fun setWaterTarget(ml: Int) {
        profileDao.get()?.let { profileDao.upsert(it.copy(waterTargetMl = ml.coerceAtLeast(0))) }
    }

    // ---- sleep

    fun sleep(day: Long): Flow<SleepDay> = dao.observeSleep(day).map { SleepDay(it) }

    /** One sleep per wake-up day: saving replaces any earlier entry for that day. */
    suspend fun saveSleep(day: Long, bedMin: Int, wakeMin: Int) {
        dao.deleteSleepForDay(day)
        dao.insertSleep(SleepLogEntity(epochDay = day, bedMin = bedMin, wakeMin = wakeMin, loggedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSleep(day: Long) = dao.deleteSleepForDay(day)

    // ---- calendar

    val proteinDays: Flow<Set<Long>> = dao.observeProteinByDay().map { l -> l.filter { it.amount > 0 }.map { it.epochDay }.toSet() }
    val waterDays: Flow<Set<Long>> = dao.observeWaterByDay().map { l -> l.filter { it.amount > 0 }.map { it.epochDay }.toSet() }
    val sleepDays: Flow<Set<Long>> = dao.observeSleepDays().map { it.toSet() }
}
