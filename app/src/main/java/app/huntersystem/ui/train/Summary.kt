package app.huntersystem.ui.train

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.huntersystem.data.SessionDetail
import app.huntersystem.data.SessionItem
import app.huntersystem.domain.CalorieCalculator
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.Record
import app.huntersystem.domain.Routines
import app.huntersystem.domain.SetLog
import app.huntersystem.domain.TrackingMode
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.NumberInputDialog
import app.huntersystem.ui.components.StatBlock
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SummaryViewModel(private val c: AppContainer, private val sessionId: Long) : ViewModel() {
    val detail: StateFlow<Loaded<SessionDetail?>?> = c.workouts.detail(sessionId).map { Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val library: StateFlow<ExerciseLibrary?> = c.exercises.library
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Personal records this workout set, compared only with workouts that started before it. */
    val records: StateFlow<List<Pair<String, Record>>> = c.workouts.detail(sessionId).map { d ->
        if (d == null) emptyList()
        else c.progress.recordsIn(sessionId, d.session.startedAt, d.items.map { it.exercise.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun logCoolDown(seconds: Int) = viewModelScope.launch {
        c.workouts.logRoutine(sessionId, Routines.COOL_DOWN_ID, seconds)
    }

    fun setDuration(minutes: Int) = viewModelScope.launch { c.workouts.setDurationMinutes(sessionId, minutes) }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        c.workouts.delete(sessionId)
        onDone()
    }
}

/** Finish summary (justFinished = true) or a past workout opened from history. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(sessionId: Long, justFinished: Boolean, onClose: () -> Unit, onEdit: (Long) -> Unit) {
    val vm = hunterViewModel(key = "summary_$sessionId") { SummaryViewModel(it, sessionId) }
    val loaded by vm.detail.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var editDuration by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (justFinished) "Workout complete" else "Workout") },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { onEdit(sessionId) }) { Icon(Icons.Filled.Edit, contentDescription = "Edit workout") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete workout") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (justFinished) {
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                ) { Text("Done") }
            }
        },
    ) { padding ->
        val l = loaded
        if (l == null || deleting) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val d = l.value
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("This workout no longer exists.") }
            return@Scaffold
        }
        val totals = d.totals
        val durationSec = (((d.session.endedAt ?: d.session.startedAt) - d.session.startedAt) / 1000).toInt()
        if (editDuration) {
            NumberInputDialog(
                title = "Workout length (minutes)",
                initial = (durationSec / 60).coerceAtLeast(1).toDouble(),
                decimals = false,
                onDismiss = { editDuration = false },
            ) {
                editDuration = false
                vm.setDuration(it.toInt().coerceIn(1, 24 * 60))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val missed = d.session.missedSets
                val title = when {
                    !justFinished -> Fmt.dayTime(d.session.startedAt)
                    missed > 0 -> "Workout saved · $missed set${if (missed == 1) "" else "s"} left undone"
                    else -> "Quest complete"
                }
                SystemPanel(title = title, accent = if (justFinished && missed > 0) HunterColors.Warning else HunterColors.MonarchViolet) {
                    if (justFinished) {
                        Text(Fmt.dayTime(d.session.startedAt), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatBlock("kcal (est.)", Fmt.kcal(totals.kcal), valueColor = HunterColors.Warning)
                        StatBlock("duration ✎", Fmt.duration(durationSec), Modifier.clickable { editDuration = true })
                        StatBlock("sets", totals.doneSets.toString())
                    }
                    val extra = buildList {
                        if (totals.volumeKg > 0) add("${Fmt.num(totals.volumeKg)} kg volume")
                        if (totals.reps > 0) add("${totals.reps} reps")
                        if (totals.holdSec > 0) add("${Fmt.duration(totals.holdSec)} held")
                        if (totals.cardioSec > 0) add("${Fmt.duration(totals.cardioSec)} cardio")
                        if (totals.distanceKm > 0) add("${Fmt.km(totals.distanceKm)} km")
                    }
                    if (extra.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (records.isNotEmpty()) {
                item {
                    SystemPanel(title = if (records.size == 1) "New record" else "${records.size} new records", accent = HunterColors.Warning) {
                        records.forEachIndexed { i, (name, r) ->
                            if (i > 0) Spacer(Modifier.height(10.dp))
                            Text("🏆 $name", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${r.kind.label}: ${r.value}  (was ${r.previous})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(d.items, key = { it.itemId }) { item -> SummaryExercise(item, d.session.bodyWeightKg) }
            item {
                val steps = Routines.coolDownFor(d.musclesWorked)
                val resolved = library?.let { Routines.resolve(steps, it) }.orEmpty()
                val seconds = steps.sumOf { it.seconds }
                val logged = d.has(Routines.COOL_DOWN_ID)
                SystemPanel(title = "Cool-down · matched to today") {
                    RoutineList(resolved, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    if (logged) {
                        Text("Cool-down logged ✓ (counted in the totals above)", color = HunterColors.Success, style = MaterialTheme.typography.labelLarge)
                    } else {
                        val routine = library?.get(Routines.COOL_DOWN_ID)
                        val kcal = routine?.let { CalorieCalculator.kcal(it.met, d.session.bodyWeightKg, seconds) } ?: 0.0
                        Button(onClick = { vm.logCoolDown(seconds) }) {
                            Text("Cool-down done (+${Fmt.kcal(kcal)} kcal)")
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this workout?") },
            text = { Text("It will be removed from your history. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    deleting = true
                    vm.delete(onClose)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryExercise(item: SessionItem, weightKg: Double) {
    val done = item.sets.filter { it.log.done }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.exercise.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${Fmt.kcal(CalorieCalculator.exerciseKcal(item.toLog(), weightKg))} kcal",
                    style = MaterialTheme.typography.labelLarge,
                    color = HunterColors.Warning,
                )
            }
            Text(
                done.joinToString("   ") { describe(item.exercise.mode, it.log) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun describe(mode: TrackingMode, s: SetLog): String = when (mode) {
    TrackingMode.REPS -> "${s.reps}"
    TrackingMode.WEIGHT_REPS -> "${Fmt.num(s.weightKg)}kg×${s.reps}"
    TrackingMode.HOLD -> "${s.durationSec}s"
    TrackingMode.DURATION -> Fmt.duration(s.durationSec)
    TrackingMode.DURATION_DISTANCE ->
        if (s.distanceKm > 0) "${Fmt.duration(s.durationSec)}, ${Fmt.km(s.distanceKm)} km" else Fmt.duration(s.durationSec)
}
