package app.huntersystem.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.SessionEntity
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.Retention
import app.huntersystem.domain.WeekSummary
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.today.SessionCard
import app.huntersystem.ui.trackers.TrackerCards
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DayViewModel(private val c: AppContainer, val epochDay: Long) : ViewModel() {
    val workouts: StateFlow<List<SessionEntity>> = c.workouts.finishedOnDay(epochDay)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Days before the 12-month window only exist as weekly totals, so they can't be edited day by day. */
    val summarised: Boolean = epochDay < c.data.detailCutoff()

    val week: StateFlow<WeekSummary?> = c.data.weeklySummaries
        .map { list -> list.firstOrNull { it.weekStart == Retention.weekStart(epochDay) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addWorkout(onCreated: (Long) -> Unit) = viewModelScope.launch {
        onCreated(c.workouts.createBackfill(epochDay))
    }
}

/** One day's log, with "+" to add missed entries. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(epochDay: Long, onBack: () -> Unit, onOpenWorkout: (Long) -> Unit, onEditWorkout: (Long) -> Unit, onOpenFoods: (Long) -> Unit) {
    val vm = hunterViewModel(key = "day_$epochDay") { DayViewModel(it, epochDay) }
    val workouts by vm.workouts.collectAsStateWithLifecycle()
    val week by vm.week.collectAsStateWithLifecycle()
    val isToday = epochDay == WorkoutRepository.today()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isToday) "Today" else longDate(epochDay)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (vm.summarised) {
                item { SectionHeader("Weekly summary") }
                item { WeekNote(week) }
                return@LazyColumn
            }
            item {
                val kcal = workouts.sumOf { it.kcal }
                SectionHeader("Workouts · ${Fmt.kcal(kcal)} kcal (est.)")
            }
            if (workouts.isEmpty()) item { EmptyNote("No workouts logged on this day.") }
            items(workouts, key = { it.id }) { s -> SessionCard(s) { onOpenWorkout(s.id) } }
            item {
                OutlinedButton(onClick = { vm.addWorkout(onEditWorkout) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(if (isToday) " Log a finished workout" else " Add a missed workout")
                }
            }
            item { SectionHeader("Trackers") }
            item { TrackerCards(day = epochDay, onOpenFoods = onOpenFoods) }
        }
    }
}


@Composable
private fun WeekNote(w: WeekSummary?) {
    val text = if (w == null) {
        "Logs older than ${Retention.KEEP_DETAIL_MONTHS} months are kept as weekly totals. Nothing was logged in this week."
    } else {
        buildString {
            append("Logs older than ${Retention.KEEP_DETAIL_MONTHS} months are kept as weekly totals. ")
            append("Week of ${longDate(w.weekStart)}: ${w.workouts} workouts on ${w.workoutDays} days, ${Fmt.kcal(w.kcal)} kcal (est.)")
            if (w.volumeKg > 0) append(", ${Fmt.kcal(w.volumeKg)} kg lifted")
            if (w.distanceKm > 0) append(", ${"%.1f".format(w.distanceKm)} km")
            append(".")
            if (w.proteinDays > 0) append(" Protein: ${Fmt.kcal(w.proteinTotalG / w.proteinDays)} g a day on ${w.proteinDays} days.")
            if (w.waterDays > 0) append(" Water: ${"%.1f".format(w.waterTotalMl / 1000.0 / w.waterDays)} L a day on ${w.waterDays} days.")
            if (w.sleepNights > 0) {
                val avg = w.sleepTotalMin / w.sleepNights
                append(" Sleep: ${avg / 60} h ${avg % 60} min a night, ${w.sleepGoodNights} of ${w.sleepNights} nights rated good.")
            }
        }
    }
    EmptyNote(text)
}
