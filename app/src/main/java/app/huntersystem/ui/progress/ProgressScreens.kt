package app.huntersystem.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.ExerciseProgress
import app.huntersystem.data.ExerciseRow
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.Progress
import app.huntersystem.domain.RecordKind
import app.huntersystem.domain.SetLog
import app.huntersystem.domain.TrackingMode
import app.huntersystem.domain.WeightEntry
import app.huntersystem.domain.WeightTrend
import app.huntersystem.ui.calendar.longDate
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.LineChart
import app.huntersystem.ui.components.NumberInputDialog
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.components.sectionColor
import app.huntersystem.ui.components.shortDate
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProgressViewModel(private val c: AppContainer) : ViewModel() {
    val weights: StateFlow<List<WeightEntry>> = c.progress.weightEntries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val exercises: StateFlow<List<ExerciseRow>> = c.progress.exercisesDone.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val profileWeight: StateFlow<Double> = c.profiles.profile.map { it?.weightKg ?: 70.0 }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 70.0)

    fun logWeight(kg: Double) = viewModelScope.launch { c.progress.logWeight(WorkoutRepository.today(), kg) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Screen(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { content(it) }
}

/** Body weight + every exercise you've done, each with its trend. */
@Composable
fun ProgressScreen(onBack: () -> Unit, onOpenExercise: (String) -> Unit) {
    val vm = hunterViewModel { ProgressViewModel(it) }
    val weights by vm.weights.collectAsStateWithLifecycle()
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    val profileKg by vm.profileWeight.collectAsStateWithLifecycle()
    var logging by remember { mutableStateOf(false) }

    Screen("Progress", onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SystemPanel(title = "Body weight", accent = HunterColors.Water) {
                    if (weights.isEmpty()) {
                        Text("Log your weight once or twice a week, same time of day (e.g. after waking up).", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val smooth = WeightTrend.smoothed(weights)
                        LineChart(smooth.map { it.epochDay to it.kg }, HunterColors.Water, { "${"%.1f".format(it)} kg" })
                        WeightTrend.change(weights, 30, WorkoutRepository.today())?.let { d ->
                            Text(
                                "30-day change: ${if (d > 0) "+" else ""}${"%.1f".format(d)} kg (${WeightTrend.AVERAGE_DAYS}-day average)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { logging = true }, modifier = Modifier.fillMaxWidth()) { Text("Log today's weight") }
                    Text(
                        "Your newest weight also updates your profile, so calories and targets follow it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { SectionHeader("Exercises · tap for charts and records") }
            if (exercises.isEmpty()) item { EmptyNote("Finish a workout and your exercises show up here.") }
            items(exercises, key = { it.exercise.id }) { row ->
                Card(
                    onClick = { onOpenExercise(row.exercise.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("●", color = sectionColor(row.exercise.section))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.exercise.name, style = MaterialTheme.typography.titleSmall)
                            Text("${row.sessions} workouts · last ${shortDate(row.lastDay)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (logging) {
        NumberInputDialog("Today's weight (kg, 30–250)", weights.lastOrNull()?.kg ?: profileKg, decimals = true, onDismiss = { logging = false }) { kg ->
            logging = false
            if (kg in 30.0..250.0) vm.logWeight(kg)
        }
    }
}

class ExerciseProgressViewModel(c: AppContainer, id: String) : ViewModel() {
    val data: StateFlow<ExerciseProgress?> = c.progress.progress(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** One exercise: trend chart, all-time records and every workout. */
@Composable
fun ExerciseProgressScreen(exerciseId: String, onBack: () -> Unit) {
    val vm = hunterViewModel(key = "progress_$exerciseId") { ExerciseProgressViewModel(it, exerciseId) }
    val p by vm.data.collectAsStateWithLifecycle()
    val d = p
    Screen(d?.exercise?.name ?: "Exercise", onBack) { padding ->
        if (d == null) return@Screen
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SystemPanel(title = d.kind.label, accent = sectionColor(d.exercise.section)) {
                    if (d.points.isEmpty()) {
                        Text("No finished sets yet.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        LineChart(d.points.map { it.epochDay to it.value }, MaterialTheme.colorScheme.primary, { Progress.format(d.kind, it) })
                        if (d.kind == RecordKind.E1RM) {
                            Text(
                                "Estimated 1-rep max = weight × (1 + reps ÷ 30) (Epley). Sets over ${Progress.E1RM_MAX_REPS} reps are left out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { SectionHeader("All-time records") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Progress.kindsFor(d.exercise.mode).forEach { k ->
                            val v = Progress.valueOf(d.allTime, k)
                            Row {
                                Text("🏆 ${k.label}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(if (v > 0) Progress.format(k, v) else "–", style = MaterialTheme.typography.titleSmall, color = HunterColors.Warning)
                            }
                        }
                    }
                }
            }
            item { SectionHeader("History · ${d.sessions} workouts") }
            items(d.history) { (day, sets) ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(longDate(day), style = MaterialTheme.typography.titleSmall)
                    Text(setsText(d.exercise.mode, sets), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun setsText(mode: TrackingMode, sets: List<SetLog>): String = when (mode) {
    TrackingMode.WEIGHT_REPS -> sets.joinToString(", ") { "${Fmt.num(it.weightKg)}×${it.reps}" }
    TrackingMode.REPS -> sets.joinToString(", ") { "${it.reps}" } + " reps"
    TrackingMode.HOLD -> sets.joinToString(", ") { "${it.durationSec}s" }
    TrackingMode.DURATION -> "${sets.sumOf { it.durationSec } / 60} min"
    TrackingMode.DURATION_DISTANCE -> "${sets.sumOf { it.durationSec } / 60} min" +
        sets.sumOf { it.distanceKm }.let { if (it > 0) ", ${Fmt.km(it)} km" else "" }
}
