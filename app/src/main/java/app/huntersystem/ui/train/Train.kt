package app.huntersystem.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.SessionEntity
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.today.SessionCard
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class TrainUi(val hasActive: Boolean = false, val history: List<SessionEntity> = emptyList())

class TrainViewModel(c: AppContainer) : ViewModel() {
    val ui: StateFlow<TrainUi> = combine(c.workouts.activeSession, c.workouts.recent(200)) { a, h -> TrainUi(a != null, h) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainUi())
}

@Composable
fun TrainScreen(
    onStartWorkout: () -> Unit,
    onBrowseLibrary: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onOpenProgress: () -> Unit,
) {
    val vm = hunterViewModel { TrainViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Train", style = MaterialTheme.typography.headlineLarge) }
        item {
            Button(onClick = onStartWorkout, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(if (ui.hasActive) "Resume workout" else "Start workout", style = MaterialTheme.typography.titleMedium)
            }
        }
        item {
            OutlinedButton(onClick = onBrowseLibrary, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Browse exercise library")
            }
        }
        item {
            OutlinedButton(onClick = onOpenProgress, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.DateRange, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Progress, records & body weight")
            }
        }
        item { SectionHeader("History") }
        if (ui.history.isEmpty()) item { EmptyNote("Finished workouts will appear here.") }
        items(ui.history, key = { it.id }) { s -> SessionCard(s) { onOpenSession(s.id) } }
    }
}
