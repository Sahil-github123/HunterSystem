package app.huntersystem.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DomainTest {

    private fun loadLibrary(): ExerciseLibraryFile =
        ExerciseLibrary.parse(File("src/main/assets/exercises.json").readText())

    @Test
    fun libraryParsesAndIsValid() {
        val file = loadLibrary()
        assertTrue("expected 100+ exercises", file.exercises.size >= 100)
        assertEquals(emptyList<String>(), ExerciseLibrary.validate(file))
        Section.entries.forEach { s -> assertTrue(file.exercises.any { it.section == s }) }
    }

    @Test
    fun pushUpExampleMatchesHandMaths() {
        // 3 x 10 push-ups, MET 3.8, 70 kg: 3 * (30 s + 60 s) = 270 s -> 3.8 * 70 * 0.075 h = 19.95 kcal
        val pushUp = loadLibrary().exercises.first { it.id == "push_up" }
        val log = ExerciseLog(pushUp, List(3) { SetLog(reps = 10, done = true) })
        assertEquals(19.95, CalorieCalculator.exerciseKcal(log, 70.0), 0.01)
    }

    @Test
    fun undoneSetsDoNotCount() {
        val pushUp = loadLibrary().exercises.first { it.id == "push_up" }
        val log = ExerciseLog(pushUp, listOf(SetLog(reps = 10, done = false)))
        assertEquals(0.0, CalorieCalculator.exerciseKcal(log, 70.0), 0.0)
    }

    @Test
    fun runningUsesSpeedTable() {
        val running = loadLibrary().exercises.first { it.id == "running" }
        // 5 km in 30 min = 10 km/h -> Compendium 12050 (6-6.3 mph) = 9.3 MET
        val set = SetLog(durationSec = 1800, distanceKm = 5.0, done = true)
        assertEquals(9.3, CalorieCalculator.metFor(running, set), 0.0)
        assertEquals(9.3 * 70 * 0.5, CalorieCalculator.setKcal(running, set, 70.0), 0.01)
        // No distance -> self-selected pace MET 10.5
        assertEquals(10.5, CalorieCalculator.metFor(running, set.copy(distanceKm = 0.0)), 0.0)
    }

    @Test
    fun totalsAddUp() {
        val lib = loadLibrary().exercises.associateBy { it.id }
        val logs = listOf(
            ExerciseLog(lib.getValue("bench_press_barbell"), listOf(SetLog(reps = 10, weightKg = 40.0, done = true), SetLog(reps = 8, weightKg = 40.0, done = true))),
            ExerciseLog(lib.getValue("plank"), listOf(SetLog(durationSec = 45, done = true))),
            ExerciseLog(lib.getValue("walking"), listOf(SetLog(durationSec = 600, distanceKm = 1.0, done = true))),
        )
        val t = CalorieCalculator.totals(logs, 70.0)
        assertEquals(720.0, t.volumeKg, 0.0)
        assertEquals(18, t.reps)
        assertEquals(45, t.holdSec)
        assertEquals(600, t.cardioSec)
        assertEquals(4, t.doneSets)
        assertTrue(t.kcal > 0)
    }

    @Test
    fun coolDownMatchesMuscles() {
        val steps = Routines.coolDownFor(listOf(Muscle.CHEST, Muscle.CHEST, Muscle.TRICEPS))
        assertEquals("cooldown_walk", steps.first().exerciseId)
        assertEquals("doorway_chest_stretch", steps[1].exerciseId)
        assertTrue(steps.any { it.exerciseId == "overhead_triceps_stretch" })
        assertEquals("deep_breathing", steps.last().exerciseId)
        assertEquals(3, Routines.coolDownFor(emptyList()).size)
    }

    @Test
    fun routinesUseLibraryAndCountCalories() {
        val lib = ExerciseLibrary(loadLibrary().exercises)
        assertTrue(lib.section(Section.WARMUP_STRETCH).size >= 20)
        // Every warm-up step resolves to a library exercise.
        assertEquals(Routines.warmUp.size, Routines.resolve(Routines.warmUp, lib).size)
        assertEquals(7, Routines.WARM_UP_MINUTES)
        val routines = Routines.routineExercises(lib)
        val warm = routines.first { it.id == Routines.WARM_UP_ID }
        val cool = routines.first { it.id == Routines.COOL_DOWN_ID }
        assertTrue("warm-up MET ${warm.met}", warm.met in 3.0..4.5)
        assertTrue("cool-down MET ${cool.met}", cool.met in 1.8..3.0)
        // Logged warm-up at 70 kg: 430 s at its MET.
        val log = ExerciseLog(warm, listOf(SetLog(durationSec = Routines.warmUpSeconds, done = true)))
        assertEquals(warm.met * 70 * Routines.warmUpSeconds / 3600.0, CalorieCalculator.exerciseKcal(log, 70.0), 0.001)
    }

    @Test
    fun stretchHoldsHaveNoRest() {
        val lib = loadLibrary().exercises.associateBy { it.id }
        val stretch = lib.getValue("seated_hamstring_stretch")
        val plank = lib.getValue("plank")
        assertEquals(60, CalorieCalculator.setSeconds(stretch, SetLog(durationSec = 60)))
        assertEquals(60 + Methods.REST_SECONDS_PER_SET, CalorieCalculator.setSeconds(plank, SetLog(durationSec = 60)))
    }

    @Test
    fun streakAndFrequent() {
        assertEquals(3, WorkoutStats.dayStreak(setOf(8L, 9L, 10L), 10L))
        assertEquals(3, WorkoutStats.dayStreak(setOf(8L, 9L, 10L), 11L))
        assertEquals(0, WorkoutStats.dayStreak(setOf(8L), 11L))
        assertEquals(listOf("b", "a"), WorkoutStats.frequentlyDone(mapOf("a" to 2, "b" to 5, "c" to 1)))
    }

    @Test
    fun baselinePrefill() {
        assertEquals(14, SetDefaults.fromBaseline(TrackingMode.REPS, Baseline("push_up", reps = 20))!!.reps)
        assertEquals(null, SetDefaults.fromBaseline(TrackingMode.REPS, Baseline("pull_up", reps = 0)))
    }

    @Test
    fun methodTextMentionsConstants() {
        val text = Methods.calorieMethodText(70.0)
        assertTrue(text.contains("${Methods.REST_SECONDS_PER_SET} s rest"))
        assertTrue(text.contains("≈ 20 kcal"))
    }

    @Test
    fun bodyValidation() {
        assertEquals(null, Profile.ageError("21"))
        assertEquals(null, Profile.heightError("175"))
        assertEquals(null, Profile.weightError("72,5"))
        assertEquals("Required", Profile.ageError(""))
        assertEquals("13–90", Profile.ageError("8"))
        assertEquals("120–230 cm", Profile.heightError("5.9"))
        assertEquals("30–250 kg", Profile.weightError("400"))
    }

    @Test
    fun sleepRatings() {
        // Sahil's example: 1:00 AM -> 8:00 AM = 7 h, midpoint 4:30 -> Good.
        val a = SleepRules.rate(60, 8 * 60)
        assertEquals(420, a.durationMin)
        assertEquals(270, a.midpointMin)
        assertEquals(Rating.GOOD, a.overall)
        // 11 PM -> 4 AM: 5 h -> Poor duration.
        assertEquals(Rating.POOR, SleepRules.rate(23 * 60, 4 * 60).overall)
        // 4 AM -> 12 PM: 8 h but midpoint 8:00 -> Poor timing.
        val c = SleepRules.rate(4 * 60, 12 * 60)
        assertEquals(Rating.GOOD, c.durationRating)
        assertEquals(Rating.POOR, c.timingRating)
        // 2 AM -> 10 AM: midpoint 6:00 -> Fair.
        assertEquals(Rating.FAIR, SleepRules.rate(2 * 60, 10 * 60).overall)
        // Daytime nap 9 AM -> 4 PM.
        assertEquals(Rating.POOR, SleepRules.rate(9 * 60, 16 * 60).timingRating)
    }

    @Test
    fun targets() {
        val p = Profile(weightKg = 72.0, goal = Goal.BUILD_MUSCLE, sex = Sex.MALE)
        assertEquals(115, Targets.proteinG(p)) // 72 * 1.6 = 115.2 -> 115
        assertEquals(130, Targets.proteinG(p.copy(goal = Goal.LOSE_WEIGHT))) // 129.6 -> 130
        assertEquals(150, Targets.proteinG(p, overrideG = 150))
        assertEquals(2000, Targets.waterMl(p, workedOut = false))
        assertEquals(2500, Targets.waterMl(p, workedOut = true))
        assertEquals(2100, Targets.waterMl(p.copy(sex = Sex.FEMALE), workedOut = true))
        assertEquals(3500, Targets.waterMl(p, workedOut = true, overrideMl = 3000))
    }

    @Test
    fun foodsParse() {
        val file = ExerciseLibrary.json.decodeFromString(FoodLibraryFile.serializer(), File("src/main/assets/foods.json").readText())
        assertTrue(file.foods.size >= 20)
        assertEquals(file.foods.size, file.foods.map { it.id }.toSet().size)
        assertTrue(file.foods.any { it.id == "egg_bhurji" })
    }

    @Test
    fun retentionWeeksAndRollUp() {
        // 2026-12-07 is a Monday.
        val monday = java.time.LocalDate.of(2026, 12, 7).toEpochDay()
        assertEquals(monday, Retention.weekStart(monday))
        assertEquals(monday, Retention.weekStart(monday + 6)) // Sunday
        assertEquals(monday + 7, Retention.weekStart(monday + 7))
        val cutoff = Retention.cutoffDay(java.time.LocalDate.of(2026, 12, 9).toEpochDay())
        assertEquals(java.time.LocalDate.of(2025, 12, 8).toEpochDay(), cutoff) // Monday of the week 12 months ago

        val sessions = listOf(
            SessionFacts(monday, 300.0, 1000.0, 50, 0, 0.0, setOf("push_up", "plank")),
            SessionFacts(monday, 100.0, 0.0, 0, 1800, 5.0, setOf("running")),
            SessionFacts(monday + 2, 200.0, 500.0, 30, 0, 0.0, setOf("push_up")),
        )
        val weeks = Retention.summarize(
            sessions,
            proteinByDay = mapOf(monday to 100.0, monday + 1 to 80.0),
            waterByDay = mapOf(monday to 2000),
            sleepByDay = mapOf(monday to SleepRules.rate(23 * 60, 7 * 60), monday + 8 to SleepRules.rate(4 * 60, 9 * 60)),
        )
        assertEquals(2, weeks.size)
        val w = weeks.first()
        assertEquals(3, w.workouts)
        assertEquals(2, w.workoutDays)
        assertEquals(600.0, w.kcal, 0.0)
        assertEquals(2, w.exerciseCounts["push_up"])
        assertEquals(180.0, w.proteinTotalG, 0.0)
        assertEquals(2, w.proteinDays)
        assertEquals(1, w.sleepGoodNights)
        assertEquals(0, weeks[1].workouts)
        assertEquals(1, weeks[1].sleepNights)
        val merged = w.merge(w)
        assertEquals(6, merged.workouts)
        assertEquals(4, merged.exerciseCounts["push_up"])
    }
}
