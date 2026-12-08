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
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.today.SessionCard
import app.huntersystem.ui.trackers.TrackerCards
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DayViewModel(private val c: AppContainer, val epochDay: Long) : ViewModel() {
    val workouts: StateFlow<List<SessionEntity>> = c.workouts.finishedOnDay(epochDay)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

