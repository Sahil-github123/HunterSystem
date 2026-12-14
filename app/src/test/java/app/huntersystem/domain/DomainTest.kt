package app.huntersystem.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // ---------------------------------------------------------------- Phase 3: recommender

    private fun lib() = ExerciseLibrary(loadLibrary().exercises)

    @Test
    fun templatesOnlyUseLibraryExercises() {
        val ids = loadLibrary().exercises.map { it.id }.toSet()
        assertEquals(emptySet<String>(), Templates.allIds - ids)
    }

    @Test
    fun weightedDoubleProgression() {
        val bench = lib()["bench_press_barbell"]!!
        val g = Goal.BUILD_MUSCLE
        // every set at the top of 8-12 -> +2.5 kg, back to 8 reps
        val up = Progression.next(bench, g, List(3) { SetLog(reps = 12, weightKg = 40.0) }, null)
        assertEquals(List(3) { SetLog(reps = 8, weightKg = 42.5) }, up.sets)
        // inside the range -> same weight, lowest set + 1
        val same = Progression.next(bench, g, listOf(SetLog(reps = 10, weightKg = 40.0), SetLog(reps = 9, weightKg = 40.0), SetLog(reps = 8, weightKg = 40.0)), null)
        assertEquals(List(3) { SetLog(reps = 9, weightKg = 40.0) }, same.sets)
        // far under the range -> 10% lighter, rounded to 2.5 kg
        val down = Progression.next(bench, g, List(3) { SetLog(reps = 4, weightKg = 40.0) }, null)
        assertEquals(35.0, down.sets.first().weightKg, 0.0)
        // first time with a baseline -> baseline weight at the bottom of the range
        val first = Progression.next(bench, g, emptyList(), Baseline("bench_press_barbell", weightKg = 50.0))
        assertEquals(SetLog(reps = 8, weightKg = 50.0), first.sets.first())
    }

    @Test
    fun bodyweightHoldAndCardioProgression() {
        val l = lib()
        val pushUp = l["push_up"]!!
        assertEquals(4, Progression.next(pushUp, Goal.BUILD_MUSCLE, List(3) { SetLog(reps = 15) }, null).sets.size)
        assertEquals(List(3) { SetLog(reps = 11) }, Progression.next(pushUp, Goal.BUILD_MUSCLE, listOf(SetLog(reps = 12), SetLog(reps = 10)), null).sets.let { it.take(3) })
        assertEquals(14, Progression.next(pushUp, Goal.BUILD_MUSCLE, emptyList(), Baseline("push_up", reps = 20)).sets.first().reps)
        val plank = l["plank"]!!
        assertEquals(35, Progression.next(plank, Goal.BUILD_MUSCLE, listOf(SetLog(durationSec = 30), SetLog(durationSec = 30)), null).sets.first().durationSec)
        assertEquals(4, Progression.next(plank, Goal.BUILD_MUSCLE, List(3) { SetLog(durationSec = 60) }, null).sets.size)
        val jog = l["jogging"]!!
        assertEquals(22 * 60, Progression.next(jog, Goal.LOSE_WEIGHT, listOf(SetLog(durationSec = 20 * 60)), null).sets.single().durationSec)
        assertEquals(PlanRules.CARDIO_MAX_MIN * 60, Progression.next(jog, Goal.LOSE_WEIGHT, listOf(SetLog(durationSec = 39 * 60)), null).sets.single().durationSec)
    }

    @Test
    fun weeklyScheduleSpreadsSessions() {
        val monday = Retention.weekStart(20_000)
        val four = Scheduler.week(monday, FrequencyType.DAYS_PER_WEEK, 4, emptySet(), false, emptyList())
        assertEquals(listOf(0L, 2L, 4L, 6L), four.filter { it.status == DayStatus.TRAIN }.map { it.epochDay - monday })
        // Logged Mon+Tue (ignored the plan) -> rest Wed, then the rest of the week reshapes.
        val wed = monday + 2
        val adapted = Scheduler.week(wed, FrequencyType.DAYS_PER_WEEK, 4, setOf(monday, monday + 1), false, emptyList())
        assertEquals(DayStatus.REST, adapted.first { it.epochDay == wed }.status)
        assertEquals(2, adapted.count { it.status == DayStatus.TRAIN })
        // Sport takes a slot: Saturday is rest in M/W/F/Su, so Sunday becomes football.
        val sport = Scheduler.week(monday, FrequencyType.DAYS_PER_WEEK, 4, emptySet(), false, listOf("football"))
        assertEquals(DayPlan(monday + 6, DayStatus.SPORT, "football"), sport.last())
        // Already played this week -> no sport slot.
        assertTrue(Scheduler.week(monday, FrequencyType.DAYS_PER_WEEK, 4, emptySet(), true, listOf("football")).none { it.status == DayStatus.SPORT })
        // Alternate days: never two in a row.
        val alt = Scheduler.week(monday, FrequencyType.ALTERNATE, 4, emptySet(), false, emptyList()).filter { it.status == DayStatus.TRAIN }.map { it.epochDay - monday }
        assertEquals(listOf(0L, 2L, 4L, 6L), alt)
    }

    @Test
    fun rotationAndExercisePicks() {
        val l = lib()
        val split = PlanRules.splitFor(5)
        // Chest was trained yesterday, nothing else ever -> Pull (first never-trained type).
        assertEquals(DayType.PULL, Recommender.nextDayType(split, Recommender.lastTrained(listOf(100L to "bench_press_barbell"), l)))
        val none = Recommender.build(DayType.FULL_BODY, Venue.GYM, Goal.BUILD_MUSCLE, l, emptyMap(), emptyMap(), emptyMap(), 70.0)
        assertEquals("back_squat_barbell", none.items.first().exercise.id)
        assertEquals(6, none.items.size)
        // Did goblet squats recently -> the plan follows you.
        val follow = Recommender.build(DayType.FULL_BODY, Venue.GYM, Goal.BUILD_MUSCLE, l, mapOf("goblet_squat" to 100L), emptyMap(), emptyMap(), 70.0)
        assertEquals("goblet_squat", follow.items.first().exercise.id)
        // Home with 0 pull-ups in the baseline -> no pull-ups suggested; lose weight adds a cardio finisher.
        val home = Recommender.build(DayType.UPPER, Venue.HOME, Goal.LOSE_WEIGHT, l, emptyMap(), emptyMap(), mapOf("pull_up" to Baseline("pull_up", reps = 0)), 70.0)
        assertTrue(home.items.none { it.exercise.id == "pull_up" })
        assertTrue(home.items.none { it.exercise.section == Section.GYM })
        assertEquals(Section.CARDIO_SPORTS, home.items.last().exercise.section)
        assertTrue(home.minutes > Routines.WARM_UP_MINUTES && home.kcal > 0)
        assertTrue(Recommender.methodText(Goal.BUILD_MUSCLE).contains("+${PlanRules.WEIGHT_STEP_KG} kg"))
    }

    // ---------------------------------------------------------------- Phase 4: Hunter Rank

    @Test
    fun rosterIsValidAndRivalsNeverLoseXp() {
        val file = Rivals.parse(File("src/main/assets/rivals.json").readText())
        assertTrue(file.rivals.size >= 20)
        assertEquals(emptyList<String>(), Rivals.validate(file))
        file.rivals.forEach { r ->
            var prev = Rivals.xpAt(r, 0)
            for (d in 1L..400L) {
                val x = Rivals.xpAt(r, d)
                assertTrue("${r.id} went down on day $d", x >= prev)
                prev = x
            }
        }
    }

    @Test
    fun ranksAndLevels() {
        assertEquals("E-I", Ranks.of(0).label)
        assertEquals("E-II", Ranks.of(500).label)
        assertEquals("D-I", Ranks.of(1_500).label)
        assertEquals("S-III", Ranks.of(44_999).label)
        assertEquals("National", Ranks.of(45_000).label)
        assertEquals("Monarch", Ranks.of(1_000_000).label)
        assertEquals(1f, Ranks.of(1_000_000).progress)
        assertEquals(0.5f, Ranks.of(250).progress, 0.01f)
    }

    @Test
    fun scoringFormula() {
        val monday = Retention.weekStart(20_000)
        val days = listOf(0L, 2L, 4L, 6L).map { DayFacts(monday + it, workouts = 1, kcal = 300.0) }
        val none = TrackerFlags(false, false, false)
        // 4 x (50 + 60 effort) + 4 x 60 tracker pool on workout days + 150 weekly bonus
        val s = Scoring.score(days, monday + 6, none, 4, 0, { 0 })
        assertEquals(440, s.workoutXp)
        assertEquals(240, s.trackerXp)
        assertEquals(150, s.weekXp)
        assertEquals(830, s.total)
        assertEquals(1, s.weekStreak)
        // Second week also met -> bonus doubles.
        val two = Scoring.score(days + days.map { it.copy(epochDay = it.epochDay + 7) }, monday + 13, none, 4, 0, { 0 })
        assertEquals(150 + 300, two.weekXp)
        // Trackers share the pool: protein + water on, only protein met -> 30.
        val f = DayFacts(monday, proteinG = 120.0, waterMl = 1000)
        assertEquals(30, ScoreRules.trackerXp(f, TrackerFlags(true, true, false), 110, 2000))
        assertEquals(60, ScoreRules.trackerXp(f, TrackerFlags(true, false, false), 110, 2000))
        assertEquals(3, Rivals.weeksToCatch(1000, 1100, 2000, 750))
        assertEquals(null, Rivals.weeksToCatch(1000, 500, 2000, 750))
        assertTrue(ScoreRules.methodText(4, none).contains("+${ScoreRules.WEEK_TARGET_XP} XP"))
    }

    // ---------------------------------------------------------------- Phase 5: Recap

    @Test
    fun recapSummarisesAPeriod() {
        val l = lib()
        val today = LocalDate(2026, 12, 9)
        val days = listOf(today - 1, today - 2, today - 3, today - 10)
        val sessions = days.map { RecapSession(it, 45, 300.0, 1000.0) }
        val ex = days.flatMap { listOf(it to "bench_press_barbell", it to "back_squat_barbell") } + (today - 10 to "football")
        val input = RecapInput(
            RecapPeriod.LAST_6_MONTHS, today, sessions, ex, 5.0, emptyMap(), emptyMap(), emptyMap(), emptyList(), l,
            TrackerFlags(false, false, false), 0, { 0 }, 3,
        )
        val r = Recap.build(input)
        assertEquals(4, r.workouts)
        assertEquals(180, r.minutes)
        assertEquals(1200.0, r.kcal, 0.0)
        assertEquals(3, r.longestStreak)
        assertEquals(listOf("Bench press (barbell)", "Squats (barbell)"), r.topExercises.map { it.name }.sorted())
        assertEquals("Football (casual)", r.sportsPlayed.single().name)
        assertTrue(r.hunterClass.endsWith("Iron Vanguard"))
        assertTrue(r.xp > 0)
        // Ranges: this year starts on 1 Jan, last year is the full previous year.
        assertEquals(java.time.LocalDate.of(2026, 1, 1).toEpochDay(), RecapPeriod.THIS_YEAR.range(today).first)
        assertEquals(365, RecapPeriod.LAST_YEAR.range(today).let { (it.last - it.first + 1).toInt() })
        // Empty period.
        assertTrue(Recap.build(input.copy(sessions = emptyList(), exerciseDays = emptyList())).isEmpty)
    }

    @Suppress("FunctionName")
    private fun LocalDate(y: Int, m: Int, d: Int): Long = java.time.LocalDate.of(y, m, d).toEpochDay()

    // ---------------------------------------------------------------- Phase 7: progress & records

    @Test
    fun e1rmAndRecords() {
        assertEquals(100.0, Progress.e1rm(100.0, 1), 0.0)
        assertEquals(133.33, Progress.e1rm(100.0, 10), 0.01)
        assertEquals(0.0, Progress.e1rm(100.0, 20), 0.0) // too many reps for a fair estimate
        val before = Progress.bests(List(3) { SetLog(reps = 8, weightKg = 60.0) })
        val now = Progress.bests(listOf(SetLog(reps = 8, weightKg = 62.5), SetLog(reps = 6, weightKg = 62.5)))
        val recs = Progress.records(TrackingMode.WEIGHT_REPS, now, before)
        assertEquals(listOf(RecordKind.E1RM, RecordKind.HEAVIEST), recs.map { it.kind })
        assertEquals("62.5 kg", recs[1].value)
        // First time ever: no records.
        assertEquals(emptyList<Record>(), Progress.records(TrackingMode.WEIGHT_REPS, now, null))
        // Bodyweight only counts reps.
        assertEquals(listOf(RecordKind.MOST_REPS), Progress.records(TrackingMode.REPS, Bests(mostReps = 16), Bests(mostReps = 15)).map { it.kind })
    }

    @Test
    fun progressPointsAndWeightTrend() {
        val h = listOf(
            SetHistory(1, 10, SetLog(reps = 10, weightKg = 40.0)), SetHistory(1, 10, SetLog(reps = 8, weightKg = 40.0)),
            SetHistory(2, 12, SetLog(reps = 10, weightKg = 42.5)),
        )
        val kind = Progress.chartKind(TrackingMode.WEIGHT_REPS, h)
        assertEquals(RecordKind.E1RM, kind)
        val pts = Progress.points(kind, h)
        assertEquals(listOf(10L, 12L), pts.map { it.epochDay })
        assertTrue(pts[1].value > pts[0].value)
        val w = listOf(WeightEntry(1, 70.0), WeightEntry(2, 72.0), WeightEntry(20, 68.0))
        assertEquals(71.0, WeightTrend.smoothed(w)[1].kg, 0.001)
        assertEquals(-3.0, WeightTrend.change(w, 7, 20)!!, 0.001)
        assertEquals(90, RestRules.seconds(TrackingMode.WEIGHT_REPS, Goal.BUILD_MUSCLE))
        assertEquals(null, RestRules.seconds(TrackingMode.DURATION, Goal.BUILD_MUSCLE))
    }

    // ---------------------------------------------------------------- Phase 8: quest progress & Hunter stats

    @Test
    fun questProgress() {
        assertEquals(null, Quest.progress(emptyList()))
        // Ticked 8 of 12 sets: not cleared.
        val half = Quest.progress(listOf(SessionSets(planned = 12, done = 8)))!!
        assertFalse(half.cleared)
        assertEquals(8, half.done)
        // Finishing the rest in a second workout clears it.
        assertTrue(Quest.progress(listOf(SessionSets(12, 8), SessionSets(4, 4)))!!.cleared)
        // Workouts saved before v1.2.0 (planned = 0) count as cleared.
        assertTrue(Quest.progress(listOf(SessionSets(0, 5)))!!.cleared)
        val byDay = Quest.byDay(listOf(1L to SessionSets(10, 10), 2L to SessionSets(10, 3)))
        assertTrue(byDay.getValue(1).cleared)
        assertFalse(byDay.getValue(2).cleared)
    }

    @Test
    fun hunterStats() {
        val lib = loadLibrary().exercises.associateBy { it.id }
        val today = 1000L
        val (cur, prev) = HunterStats.windows(today, firstDay = today - 3)
        assertEquals(StatRules.MIN_WINDOW_DAYS, cur.days) // a new hunter is judged on at least a week
        assertEquals(null, prev)
        val (full, before) = HunterStats.windows(today, firstDay = today - 100)
        assertEquals(28, full.days)
        assertEquals((today - 55)..(today - 28), before!!.range)

        fun set(id: String, session: Long, day: Long, log: SetLog) = DoneSet(id, session, day, day * 1000, log)
        val sets = buildList {
            // Bench three times, heavier each time: the 2nd and 3rd workouts set records, the 1st doesn't.
            listOf(40.0, 42.5, 45.0).forEachIndexed { i, kg ->
                repeat(4) { add(set("bench_press_barbell", i + 1L, today - 10 + i * 3, SetLog(reps = 8, weightKg = kg))) }
            }
            add(set("running", 9, today - 2, SetLog(durationSec = 30 * 60, distanceKm = 5.0)))
            add(set(Routines.WARM_UP_ID, 1, today - 10, SetLog(durationSec = 300)))
        }
        val records = HunterStats.recordDays(sets, { lib[it] }, emptyMap())
        assertEquals(listOf(today - 7, today - 4), records)
        val t = HunterStats.totals(sets, { lib[it] }, full, vitality = 0.5, recordDays = records)
        assertEquals(12, t.strengthSets)
        assertEquals(30.0, t.cardioMin, 0.01)
        assertEquals(5.0, t.mobilityMin, 0.01)
        assertEquals(4, t.workoutDays)
        val scores = HunterStats.scores(t, weeklyTarget = 3).associateBy { it.kind }
        assertEquals(19, scores.getValue(StatKind.STR).score) // 12 of 64 sets
        assertEquals(5, scores.getValue(StatKind.STA).score) // 30 of 600 min
        assertEquals(33, scores.getValue(StatKind.DIS).score) // 4 of 12 days
        assertEquals(50, scores.getValue(StatKind.VIT).score)
        assertEquals(33, scores.getValue(StatKind.GRW).score) // 2 of 6 records
        assertEquals("E", scores.getValue(StatKind.STR).grade)
        // Vitality disappears when every tracker is off.
        assertEquals(5, HunterStats.scores(t.copy(vitality = null), 3).size)
        val v = HunterStats.vitality(full, TrackerFlags(protein = true, water = false, sleep = false), mapOf(today to 150.0), 120, emptyMap(), { 3000 }, emptySet())
        assertEquals(1.0 / 28, v!!, 0.0001)
        assertEquals("S", StatRules.grade(95))
    }

    @Test
    fun reminderSchedule() {
        val now = java.time.LocalDateTime.of(2026, 12, 12, 10, 30) // a Saturday
        val off = ReminderSettings()
        assertEquals(null, ReminderSchedule.next(ReminderKind.WORKOUT, off, now))
        val s = ReminderSettings(workout = true, water = true, weighIn = true, sleep = true)
        assertEquals(now.withHour(18).withMinute(0), ReminderSchedule.next(ReminderKind.WORKOUT, s, now))
        // Sleep at 09:00 has passed today, so tomorrow.
        assertEquals(java.time.LocalDateTime.of(2026, 12, 13, 9, 0), ReminderSchedule.next(ReminderKind.SLEEP, s, now))
        // Water every 2 h from 09:00: next slot after 10:30 is 11:00; after 21:00 it rolls to tomorrow 09:00.
        assertEquals(now.withHour(11).withMinute(0), ReminderSchedule.next(ReminderKind.WATER, s, now))
        assertEquals(java.time.LocalDateTime.of(2026, 12, 13, 9, 0), ReminderSchedule.next(ReminderKind.WATER, s, now.withHour(21).withMinute(0)))
        // Weigh-in Mondays 08:00.
        assertEquals(java.time.LocalDateTime.of(2026, 12, 14, 8, 0), ReminderSchedule.next(ReminderKind.WEIGH_IN, s, now))
        // Settings survive a round trip and bad text falls back to defaults.
        assertEquals(s, ReminderSettings.decode(s.encode()))
        assertEquals(ReminderSettings(), ReminderSettings.decode("not json"))
        assertEquals("Every 1.5 h, 09:00–21:00", ReminderSchedule.waterText(s.copy(waterEveryMin = 90)))
    }

    // ---------------------------------------------------------------- Phase 9: System challenges

    @Test
    fun systemChallenges() {
        val setup = ChallengeSetup(TrackerFlags(protein = true, water = true, sleep = true), Goal.BUILD_MUSCLE, 120, { if (it) 3500 else 3000 })
        // Stable: the same day always gives the same challenge, and it never repeats yesterday's.
        assertEquals(Challenges.daily(500, setup), Challenges.daily(500, setup))
        (1L..60L).forEach { d -> assertTrue(Challenges.daily(d, setup).kind != Challenges.daily(d - 1, setup).kind) }
        // Variety over two months.
        assertTrue((1L..60L).map { Challenges.daily(it, setup).kind }.toSet().size >= 4)
        // Trackers that are off never show up.
        val noTrackers = setup.copy(on = TrackerFlags(false, false, false))
        (1L..60L).forEach { d ->
            assertTrue(Challenges.daily(d, noTrackers).kind in setOf(ChallengeKind.MOBILITY, ChallengeKind.CARDIO))
        }
        // A day that meets everything clears its daily challenge, whichever it is.
        val all = DayFacts(100, workouts = 1, kcal = 400.0, proteinG = 150.0, waterMl = 4000, sleep = Rating.GOOD, strengthSets = 20, cardioMin = 40, mobilityMin = 15)
        assertTrue(Challenges.dailyStatus(all, 100, setup).done)
        assertFalse(Challenges.dailyStatus(DayFacts(100), 100, setup).done)
        // XP: +25 for the day, +100 when the week's challenge is met too.
        val monday = Retention.weekStart(100)
        val week = (monday..monday + 6).map { all.copy(epochDay = it) }
        assertTrue(Challenges.weeklyStatus(week, monday, setup).done)
        val (daily, weekly) = Challenges.xp(week, monday + 6, setup)
        assertEquals(7 * Challenges.DAILY_XP, daily.values.sum())
        assertEquals(Challenges.WEEKLY_XP, weekly.getValue(monday))
        // Scoring adds them only when asked, so old totals don't change.
        val water = { _: Boolean -> 3000 }
        val plain = Scoring.score(week, monday + 6, setup.on, 3, 120, water)
        val withC = Scoring.score(week, monday + 6, setup.on, 3, 120, water, challenges = setup)
        assertEquals(plain.total + 7 * Challenges.DAILY_XP + Challenges.WEEKLY_XP, withC.total)
        assertEquals(7 * Challenges.DAILY_XP + Challenges.WEEKLY_XP, withC.challengeXp)
        assertEquals(plain.trackerXp, withC.trackerXp)
        assertEquals("1.2 / 3.0 L", ChallengeStatus(Challenges.daily(1, setup).copy(kind = ChallengeKind.WATER, target = 3.0, unit = "L"), 1.2).progressText)
    }

    @Test
    fun rivalRanksAndProfiles() {
        val file = Rivals.parse(File("src/main/assets/rivals.json").readText())
        val start = file.rivals.associate { it.id to Ranks.of(it.startXp).tier.code }
        assertEquals("E", start["mumen_rider"])
        assertEquals("A", start["yuji_itadori"])
        assertEquals("S", start["cha_hae_in"])
        assertEquals("National", start["satoru_gojo"])
        assertEquals("Monarch", start["sung_jinwoo"])
        assertEquals("Monarch", start["saitama"])
        // Every built-in character has a full radar profile.
        file.rivals.forEach { r -> assertEquals(StatKind.entries.size, Rivals.statsOf(r).size) }
        assertEquals(100, Rivals.statsOf(file.rivals.first { it.id == "saitama" }).getValue(StatKind.STR))
        // Custom rivals get an even profile from their pace.
        val custom = Rival(id = "c", name = "Friend", startXp = 0, xpPerWeek = 700, custom = true)
        assertEquals(setOf(77), Rivals.statsOf(custom).values.toSet())
    }
}
