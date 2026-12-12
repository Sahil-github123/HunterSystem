package app.huntersystem.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.SessionEntity
import app.huntersystem.data.TodayPlan
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.Profile
import app.huntersystem.domain.SystemEvent
import app.huntersystem.domain.Venue
import app.huntersystem.ui.rank.SystemMessages
import app.huntersystem.domain.WorkoutStats
import app.huntersystem.ui.components.AnimatedNumber
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.components.StatBlock
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import app.huntersystem.ui.trackers.TrackerCards
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.huntersystem.domain.ChallengeStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class TodayUi(
    val profile: Profile? = null,
    val kcalToday: Double = 0.0,
    val sessionsToday: Int = 0,
    val sessionsThisWeek: Int = 0,
    val streak: Int = 0,
    val hasActive: Boolean = false,
)

class TodayViewModel(private val c: AppContainer) : ViewModel() {
    private val weekStartMillis: Long = LocalDate.now()
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val ui: StateFlow<TodayUi> = combine(
        c.profiles.profile,
        c.workouts.finishedSince(weekStartMillis),
        c.workouts.workoutDays,
        c.workouts.activeSession,
    ) { profile, week, days, active ->
        val today = WorkoutRepository.today()
        val todays = week.filter { it.epochDay == today }
        TodayUi(
            profile = profile,
            kcalToday = todays.sumOf { it.kcal },
            sessionsToday = todays.size,
            sessionsThisWeek = week.size,
            streak = WorkoutStats.dayStreak(days, today),
            hasActive = active != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUi())

    private val plans = c.plans

    val plan: StateFlow<TodayPlan?> = plans.today
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val events: StateFlow<List<SystemEvent>> = c.ranks.state.map { it?.events.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Today's daily and this week's weekly System challenge. */
    val challenges: StateFlow<Pair<ChallengeStatus, ChallengeStatus>?> = c.ranks.state.map { s -> s?.let { it.daily to it.weekly } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { c.ranks.initIfNeeded() }
    }

    fun markSeen() = viewModelScope.launch { c.ranks.markSeen() }

    var starting by mutableStateOf(false)
        private set

    fun setVenue(v: Venue) {
        plans.venueChoice.value = v
    }

    /** Creates the workout from the plan, then opens it. */
    fun startPlan(onStarted: () -> Unit) {
        val p = plan.value ?: return
        if (starting) return
        starting = true
        viewModelScope.launch {
            try {
                plans.start(p.session)
                onStarted()
            } finally {
                starting = false
            }
        }
    }
}

@Composable
fun TodayScreen(
    onStartWorkout: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFoods: (Long) -> Unit,
    onOpenRank: () -> Unit,
) {
    val vm = hunterViewModel { TodayViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val challenges by vm.challenges.collectAsStateWithLifecycle()
    val target = ui.profile?.sessionsPerWeekTarget ?: 4

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Fmt.longToday(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Hello, ${ui.profile?.displayName ?: "Hunter"}", style = MaterialTheme.typography.headlineLarge)
                }
                IconButton(onClick = onOpenCalendar) {
                    Icon(Icons.Filled.DateRange, contentDescription = "Calendar", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            SystemPanel(title = "Status") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        AnimatedNumber(ui.kcalToday.toInt(), MaterialTheme.typography.headlineSmall, HunterColors.Warning)
                        Text("kcal today (est.)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatBlock("this week", "${ui.sessionsThisWeek} / $target")
                    StatBlock("day streak", ui.streak.toString(), valueColor = HunterColors.MonarchViolet)
                }
            }
        }
        if (events.isNotEmpty()) {
            item {
                SystemMessages(events) { vm.markSeen() }
                TextButton(onClick = onOpenRank) { Text("Open Hunter Rank") }
            }
        }
        item {
            val p = plan
            if (p == null) {
                // Plan still loading (first frame): keep a working start button.
                Button(onClick = onStartWorkout, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(if (ui.hasActive) "Resume workout" else "Start workout", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                PlanCard(
                    plan = p,
                    hasActive = ui.hasActive,
                    starting = vm.starting,
                    onStartPlan = { vm.startPlan(onStartWorkout) },
                    onStartEmpty = onStartWorkout,
                    onResume = onStartWorkout,
                    onVenue = vm::setVenue,
                )
            }
        }
        challenges?.let { (daily, weekly) ->
            item(key = "challenges") {
                val today = WorkoutRepository.today()
                ChallengesPanel(daily, weekly, weekDaysLeft = (weekly.challenge.start + 6 - today + 1).toInt())
            }
        }
        item { TrackerCards(day = WorkoutRepository.today(), onOpenFoods = onOpenFoods) }
    }
}

@Composable
fun SessionCard(s: SessionEntity, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Fmt.dayTime(s.startedAt), style = MaterialTheme.typography.titleMedium)
                val mins = ((s.endedAt ?: s.startedAt) - s.startedAt) / 1000
                val vol = if (s.volumeKg > 0) " · ${Fmt.num(s.volumeKg)} kg volume" else ""
                Text("${Fmt.duration(mins.toInt())}$vol", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${Fmt.kcal(s.kcal)} kcal", style = MaterialTheme.typography.titleMedium, color = HunterColors.Warning)
        }
    }
}

