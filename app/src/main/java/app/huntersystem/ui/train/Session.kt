package app.huntersystem.ui.train

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.SessionDetail
import app.huntersystem.data.SessionEntity
import app.huntersystem.data.SessionItem
import app.huntersystem.data.SetRow
import app.huntersystem.domain.CalorieCalculator
import app.huntersystem.domain.Methods
import app.huntersystem.domain.Routines
import app.huntersystem.domain.TrackingMode
import app.huntersystem.ui.components.AnimatedNumber
import app.huntersystem.ui.components.DoneTick
import app.huntersystem.ui.components.EmptyNote
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.NumberStepper
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SessionViewModel(private val c: AppContainer) : ViewModel() {
    /** null until loaded; Loaded(null) means no active session. */
    val detail: StateFlow<Loaded<SessionDetail?>?> = c.workouts.activeDetail
        .map { Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var startRequested = false

    fun ensureStarted() {
        if (startRequested) return
        startRequested = true
        viewModelScope.launch { c.workouts.startOrResume() }
    }

    fun setWarmUp(sessionId: Long, state: String) = viewModelScope.launch { c.workouts.setWarmUp(sessionId, state) }
    fun addSet(itemId: Long) = viewModelScope.launch { c.workouts.addSet(itemId) }
    fun updateSet(itemId: Long, row: SetRow) = viewModelScope.launch { c.workouts.updateSet(row, itemId) }
    fun deleteSet(setId: Long) = viewModelScope.launch { c.workouts.deleteSet(setId) }
    fun removeExercise(itemId: Long) = viewModelScope.launch { c.workouts.removeExercise(itemId) }

    fun finish(sessionId: Long, onDone: (Long?) -> Unit) = viewModelScope.launch {
        onDone(c.workouts.finish(sessionId))
    }

    fun discard(sessionId: Long, onDone: () -> Unit) = viewModelScope.launch {
        c.workouts.delete(sessionId)
        onDone()
    }
}

data class Loaded<T>(val value: T)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onFinished: (Long) -> Unit,
    onDiscarded: () -> Unit,
) {
    val vm = hunterViewModel { SessionViewModel(it) }
    LaunchedEffect(Unit) { vm.ensureStarted() }
    val loaded by vm.detail.collectAsStateWithLifecycle()
    val detail = loaded?.value

    var menu by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Workout")
                        if (detail != null) {
                            Text(
                                Fmt.clock((now - detail.session.startedAt).coerceAtLeast(0) / 1000),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (detail != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Discard workout") }, onClick = {
                                    menu = false
                                    confirmDiscard = true
                                })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (detail != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(onClick = onAddExercise, modifier = Modifier.weight(1f).height(52.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Exercise")
                        }
                        Button(
                            onClick = { confirmFinish = true },
                            enabled = !finishing,
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) { Text("Finish") }
                    }
                }
            }
        },
    ) { padding ->
        if (detail == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val totals = detail.totals
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SystemPanel(title = "Live estimate") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                AnimatedNumber(totals.kcal.toInt(), MaterialTheme.typography.headlineLarge, HunterColors.Warning)
                                Text(" kcal (est.)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val parts = buildList {
                                add("${totals.doneSets} sets done")
                                if (totals.volumeKg > 0) add("${Fmt.num(totals.volumeKg)} kg volume")
                                if (totals.distanceKm > 0) add("${Fmt.km(totals.distanceKm)} km")
                            }
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showMethod = true }) {
                            Icon(Icons.Filled.Info, contentDescription = "How is this calculated?", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (detail.session.warmUpState == SessionEntity.WARM_UP_PENDING) {
                item(key = "warmup") {
                    WarmUpCard(
                        onDone = { vm.setWarmUp(detail.session.id, SessionEntity.WARM_UP_DONE) },
                        onSkip = { vm.setWarmUp(detail.session.id, SessionEntity.WARM_UP_SKIPPED) },
                    )
                }
            }
            if (detail.items.isEmpty()) {
                item { EmptyNote("No exercises yet. Tap \"+ Exercise\" to add some.") }
            }
            items(detail.items, key = { it.itemId }) { item ->
                ExerciseCard(
                    item = item,
                    weightKg = detail.session.bodyWeightKg,
                    onUpdate = { row -> vm.updateSet(item.itemId, row) },
                    onAddSet = { vm.addSet(item.itemId) },
                    onDeleteSet = { vm.deleteSet(it) },
                    onRemove = { vm.removeExercise(item.itemId) },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        if (showMethod) {
            InfoDialog("How calories are estimated", Methods.calorieMethodText(detail.session.bodyWeightKg)) { showMethod = false }
        }
        if (confirmDiscard) {
            AlertDialog(
                onDismissRequest = { confirmDiscard = false },
                title = { Text("Discard this workout?") },
                text = { Text("Everything logged in this session will be deleted.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDiscard = false
                        vm.discard(detail.session.id, onDiscarded)
                    }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep") } },
            )
        }
        if (confirmFinish) {
            val undone = detail.items.sumOf { i -> i.sets.count { !it.log.done } }
            AlertDialog(
                onDismissRequest = { confirmFinish = false },
                title = { Text(if (totals.doneSets == 0) "Nothing ticked yet" else "Finish workout?") },
                text = {
                    Text(
                        when {
                            totals.doneSets == 0 -> "Tick the sets you completed first. Finishing now will discard this empty workout."
                            undone > 0 -> "$undone unticked set(s) will be dropped. Only ticked sets are saved."
                            else -> "Nice work. Your summary and cool-down are next."
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmFinish = false
                        finishing = true
                        vm.finish(detail.session.id) { id ->
                            finishing = false
                            if (id != null) onFinished(id) else onDiscarded()
                        }
                    }) { Text("Finish") }
                },
                dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
            )
        }
    }
}

@Composable
private fun WarmUpCard(onDone: () -> Unit, onSkip: () -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    SystemPanel(title = "Warm-up · ${Routines.WARM_UP_MINUTES} min", accent = HunterColors.MonarchViolet, modifier = Modifier.animateContentSize()) {
        Text(
            "Prepare your body. Do these in order, then start your first exercise.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { expanded = !expanded },
        )
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Routines.warmUp.forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("${i + 1}.", modifier = Modifier.width(24.dp), color = HunterColors.MonarchViolet)
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(step.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(step.amount, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(step.cue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDone) { Text("Warm-up done") }
            TextButton(onClick = onSkip) { Text("Skip") }
        }
    }
}

@Composable
private fun ExerciseCard(
    item: SessionItem,
    weightKg: Double,
    onUpdate: (SetRow) -> Unit,
    onAddSet: () -> Unit,
    onDeleteSet: (Long) -> Unit,
    onRemove: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var confirmRemove by remember { mutableStateOf(false) }
    val ex = item.exercise
    val kcal = CalorieCalculator.exerciseKcal(item.toLog(), weightKg)
    Card(
        Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ex.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${ex.musclesLabel} · ≈ ${Fmt.kcal(kcal)} kcal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { confirmRemove = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove exercise", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            item.sets.forEachIndexed { index, row ->
                SetRowView(
                    index = index,
                    mode = ex.mode,
                    row = row,
                    onChange = onUpdate,
                    onToggleDone = {
                        if (!row.log.done) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onUpdate(row.copy(log = row.log.copy(done = !row.log.done)))
                    },
                    onDelete = { onDeleteSet(row.id) },
                )
            }
            TextButton(onClick = onAddSet) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (item.sets.isEmpty()) "Add set" else "Add set (copy last)")
            }
        }
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove ${ex.name}?") },
            text = { Text("Its sets in this workout will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SetRowView(
    index: Int,
    mode: TrackingMode,
    row: SetRow,
    onChange: (SetRow) -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
) {
    val log = row.log
    fun set(newLog: app.huntersystem.domain.SetLog) = onChange(row.copy(log = newLog))
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Text(
                "${index + 1}",
                style = MaterialTheme.typography.titleMedium,
                color = if (log.done) HunterColors.Success else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp).clickable { menu = true }.padding(vertical = 8.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Delete set ${index + 1}") }, onClick = {
                    menu = false
                    onDelete()
                })
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            when (mode) {
                TrackingMode.REPS -> NumberStepper(log.reps.toDouble(), 1.0, "reps", max = 500.0, dialogTitle = "Reps") {
                    set(log.copy(reps = it.toInt()))
                }
                TrackingMode.WEIGHT_REPS -> {
                    NumberStepper(log.weightKg, 2.5, "kg", max = 500.0, decimals = true, dialogTitle = "Weight (kg)") {
                        set(log.copy(weightKg = it))
                    }
                    NumberStepper(log.reps.toDouble(), 1.0, "reps", max = 500.0, dialogTitle = "Reps") {
                        set(log.copy(reps = it.toInt()))
                    }
                }
                TrackingMode.HOLD -> NumberStepper(log.durationSec.toDouble(), 5.0, "sec", max = 3600.0, dialogTitle = "Seconds") {
                    set(log.copy(durationSec = it.toInt()))
                }
                TrackingMode.DURATION -> NumberStepper(log.durationSec / 60.0, 5.0, "min", max = 600.0, dialogTitle = "Minutes") {
                    set(log.copy(durationSec = (it * 60).toInt()))
                }
                TrackingMode.DURATION_DISTANCE -> {
                    NumberStepper(log.durationSec / 60.0, 5.0, "min", max = 600.0, dialogTitle = "Minutes") {
                        set(log.copy(durationSec = (it * 60).toInt()))
                    }
                    NumberStepper(log.distanceKm, 0.5, "km", max = 300.0, decimals = true, dialogTitle = "Distance (km)") {
                        set(log.copy(distanceKm = it))
                    }
                }
            }
        }
        DoneTick(log.done, onToggleDone)
    }
}
