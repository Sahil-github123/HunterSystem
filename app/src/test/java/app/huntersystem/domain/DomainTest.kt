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
        assertEquals("Easy walk", steps.first().name)
        assertEquals("Doorway chest stretch", steps[1].name)
        assertTrue(steps.any { it.name == "Overhead triceps stretch" })
        assertEquals("Deep breathing", steps.last().name)
        assertEquals(3, Routines.coolDownFor(emptyList()).size)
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
}
