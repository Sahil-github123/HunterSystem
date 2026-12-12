package app.huntersystem.data

import app.huntersystem.domain.DayPlan
import app.huntersystem.domain.DayStatus
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.Goal
import app.huntersystem.domain.PlanRules
import app.huntersystem.domain.PlannedSession
import app.huntersystem.domain.Quest
import app.huntersystem.domain.QuestProgress
import app.huntersystem.domain.SessionSets
import app.huntersystem.domain.Recommender
import app.huntersystem.domain.Retention
import app.huntersystem.domain.Scheduler
import app.huntersystem.domain.Section
import app.huntersystem.domain.TrainingSetup
import app.huntersystem.domain.Venue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Everything the Today screen needs to show the plan. */
data class TodayPlan(
    val week: List<DayPlan>,
    val today: DayPlan,
    /** One-sentence reason when today is a rest day. */
    val restReason: String?,
    /** Today's session; on a rest day or after training, the next one (for "train anyway" / preview). */
    val session: PlannedSession,
    val venue: Venue,
    /** True when the profile says "Both", so the card offers a Gym / Home switch. */
    val venueChoosable: Boolean,
    val goal: Goal,
    /** Quest results for this week's days that had a finished workout. */
    val quests: Map<Long, QuestProgress> = emptyMap(),
)

class PlanRepository(
    private val dao: WorkoutDao,
    private val exercises: ExerciseRepository,
    private val profiles: ProfileRepository,
    private val workouts: WorkoutRepository,
) {
    /** Gym / Home picked on the card (only for "Both"); null = guess from your last workout. Resets when the app restarts. */
    val venueChoice = MutableStateFlow<Venue?>(null)

    private val history: Flow<List<DayExercise>> =
        dao.observeDayExercises(WorkoutRepository.today() - PlanRules.PREFER_RECENT_DAYS)

    private val quests: Flow<Map<Long, QuestProgress>> =
        dao.observeSessionSets(Retention.weekStart(WorkoutRepository.today()))
            .map { rows -> Quest.byDay(rows.map { it.epochDay to SessionSets(planned = it.allSets + it.missedSets, done = it.doneSets) }) }

    val today: Flow<TodayPlan?> = combine(
        profiles.profile, profiles.baselines, exercises.library, history, venueChoice,
    ) { profile, baselines, lib, hist, choice -> Inputs(profile ?: return@combine null, baselines, lib, hist, choice) }
        .map { it?.let { input -> compute(input) } }
        .combine(quests) { plan, q -> plan?.copy(quests = q) }

    private data class Inputs(
        val profile: app.huntersystem.domain.Profile,
        val baselines: Map<String, app.huntersystem.domain.Baseline>,
        val lib: ExerciseLibrary,
        val history: List<DayExercise>,
        val choice: Venue?,
    )

    private suspend fun compute(i: Inputs): TodayPlan {
        val p = i.profile
        val today = WorkoutRepository.today()
        val monday = Retention.weekStart(today)
        val pairs = i.history.map { it.epochDay to it.exerciseId }
        val trainedDays = i.history.map { it.epochDay }.toSet()
        val sportThisWeek = i.history.any { it.epochDay >= monday && i.lib[it.exerciseId]?.isSport == true }

        val week = Scheduler.week(today, p.frequencyType, p.sessionsPerWeekTarget, trainedDays, sportThisWeek, p.favouriteSports)
        val day = week.first { it.epochDay == today }
        val venue = when (p.trainingSetup) {
            TrainingSetup.GYM -> Venue.GYM
            TrainingSetup.HOME -> Venue.HOME
            TrainingSetup.BOTH -> i.choice ?: lastVenue(i.history, i.lib)
        }
        val recentUse = i.history.groupBy { it.exerciseId }.mapValues { (_, v) -> v.maxOf { it.epochDay } }

        val sport = day.sportId?.let { i.lib[it] }
        val session = if (day.status == DayStatus.SPORT && sport != null) {
            Recommender.sport(sport, workouts.lastSetsFor(listOf(sport.id))[sport.id].orEmpty(), p.goal, p.weightKg)
        } else {
            val type = Recommender.nextDayType(PlanRules.splitFor(p.sessionsPerWeekTarget), Recommender.lastTrained(pairs, i.lib))
            // First pass picks the exercises; the second adds progression from their last logged sets.
            val draft = Recommender.build(type, venue, p.goal, i.lib, recentUse, emptyMap(), i.baselines, p.weightKg)
            val last = workouts.lastSetsFor(draft.items.map { it.exercise.id })
            Recommender.build(type, venue, p.goal, i.lib, recentUse, last, i.baselines, p.weightKg)
        }
        return TodayPlan(
            week = week,
            today = day,
            restReason = if (day.status == DayStatus.REST) Scheduler.restReason(today, p.frequencyType, p.sessionsPerWeekTarget, trainedDays) else null,
            session = session,
            venue = venue,
            venueChoosable = p.trainingSetup == TrainingSetup.BOTH,
            goal = p.goal,
        )
    }

    /** Gym if your most recent workout used gym equipment, otherwise Home. Gym when there's no history. */
    private fun lastVenue(history: List<DayExercise>, lib: ExerciseLibrary): Venue {
        val lastDay = history.maxOfOrNull { it.epochDay } ?: return Venue.GYM
        val sections = history.filter { it.epochDay == lastDay }.mapNotNull { lib[it.exerciseId]?.section }
        return when {
            Section.GYM in sections -> Venue.GYM
            Section.BODYWEIGHT in sections -> Venue.HOME
            else -> Venue.GYM
        }
    }

    suspend fun start(plan: PlannedSession): Long = workouts.startPlanned(plan)
}
