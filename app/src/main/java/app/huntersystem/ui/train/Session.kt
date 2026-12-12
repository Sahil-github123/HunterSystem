package app.huntersystem.ui.train

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.LinearProgressIndicator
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
import app.huntersystem.RestState
import app.huntersystem.domain.Goal
import app.huntersystem.domain.RestRules
import app.huntersystem.data.SessionDetail
import app.huntersystem.data.SessionEntity
import app.huntersystem.data.SessionItem
import app.huntersystem.data.SetRow
import app.huntersystem.domain.CalorieCalculator
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.Methods
import app.huntersystem.domain.ResolvedStep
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [editId] null = the live (active) workout; otherwise an already-finished workout being edited. */
class SessionViewModel(private val c: AppContainer, val editId: Long?) : ViewModel() {
    /** null until loaded; Loaded(null) means there is no such session. */
    val detail: StateFlow<Loaded<SessionDetail?>?> =
        (if (editId == null) c.workouts.activeDetail else c.workouts.detail(editId))
            .map { Loaded(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val library: StateFlow<ExerciseLibrary?> = c.exercises.library
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The rest countdown between sets (live workouts only). */
    val rest: StateFlow<RestState?> = c.restTimer.state

    private var startRequested = false

    /** A set was just ticked in the live workout: start resting for the exercise's default time. */
    fun startRest(item: SessionItem) {
        if (editId != null) return
        viewModelScope.launch {
            val goal = c.profiles.profile.first()?.goal ?: Goal.BUILD_MUSCLE
            RestRules.seconds(item.exercise.mode, goal)?.let { c.restTimer.start(item.exercise.name, it) }
        }
    }

    fun adjustRest(deltaSec: Int) = c.restTimer.adjust(deltaSec)
    fun skipRest() = c.restTimer.skip()

    fun ensureStarted() {
        if (editId != null || startRequested) return
        startRequested = true
        viewModelScope.launch { c.workouts.startOrResume() }
    }

    fun logWarmUp(sessionId: Long) = viewModelScope.launch {
        c.workouts.logRoutine(sessionId, Routines.WARM_UP_ID, Routines.warmUpSeconds)
    }

    fun logCoolDown(sessionId: Long, seconds: Int) = viewModelScope.launch {
        c.workouts.logRoutine(sessionId, Routines.COOL_DOWN_ID, seconds)
    }

    fun skipWarmUp(sessionId: Long) = viewModelScope.launch { c.workouts.setWarmUp(sessionId, SessionEntity.WARM_UP_SKIPPED) }
    fun setDuration(sessionId: Long, minutes: Int) = viewModelScope.launch { c.workouts.setDurationMinutes(sessionId, minutes) }
    fun addSet(sessionId: Long, itemId: Long) = viewModelScope.launch { c.workouts.addSet(sessionId, itemId) }
    fun updateSet(sessionId: Long, itemId: Long, row: SetRow) = viewModelScope.launch { c.workouts.updateSet(sessionId, itemId, row) }
    fun deleteSet(sessionId: Long, setId: Long) = viewModelScope.launch { c.workouts.deleteSet(sessionId, setId) }
    fun removeExercise(sessionId: Long, itemId: Long) = viewModelScope.launch { c.workouts.removeExercise(sessionId, itemId) }

    /** Finishing a live workout, or saving an edited one. Calls back with null if the workout ended up empty. */
    fun finish(sessionId: Long, minutes: Int? = null, onDone: (Long?) -> Unit) = viewModelScope.launch {
        if (editId == null) c.restTimer.skip()
        onDone(c.workouts.finish(sessionId, minutes))
    }

    fun discard(sessionId: Long, onDone: () -> Unit) = viewModelScope.launch {
        if (editId == null) c.restTimer.skip()
        c.workouts.delete(sessionId)
        onDone()
    }
}

data class Loaded<T>(val value: T)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    editId: Long?,
    onBack: () -> Unit,
    onAddExercise: (sessionId: Long) -> Unit,
    onFinished: (Long) -> Unit,
    onDiscarded: () -> Unit,
) {
    val vm = hunterViewModel(key = "session_${editId ?: "live"}") { SessionViewModel(it, editId) }
    val editMode = editId != null
    LaunchedEffect(Unit) { vm.ensureStarted() }
    val loaded by vm.detail.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val rest by vm.rest.collectAsStateWithLifecycle()
    val detail = loaded?.value

    var menu by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }

    // Leaving the editor saves it: unticked sets and empty exercises are cleaned up and totals recomputed.
    fun saveEdits() {
        val d = detail ?: return onBack()
        if (finishing) return
        finishing = true
        vm.finish(d.session.id) { id -> if (id != null) onFinished(id) else onDiscarded() }
    }
    BackHandler(enabled = editMode) { saveEdits() }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (!editMode) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    // A finished/edited workout that no longer exists (e.g. deleted elsewhere): just leave.
    LaunchedEffect(loaded) {
        if (editMode && loaded != null && loaded?.value == null) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (editMode) "Edit workout" else "Workout")
                        if (detail != null) {
                            Text(
                                if (editMode) Fmt.dayTime(detail.session.startedAt)
                                else Fmt.clock((now - detail.session.startedAt).coerceAtLeast(0L) / 1000),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (editMode) saveEdits() else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (detail != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(if (editMode) "Delete workout" else "Discard workout") }, onClick = {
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
                  Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    val r = rest
                    if (!editMode && r != null) {
                        RestBar(r, now, onAdjust = vm::adjustRest, onSkip = vm::skipRest)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(onClick = { onAddExercise(detail.session.id) }, modifier = Modifier.weight(1f).height(52.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Exercise")
                        }
                        Button(
                            onClick = { if (editMode) saveEdits() else confirmFinish = true },
                            enabled = !finishing,
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) { Text(if (editMode) "Save" else "Finish") }
                    }
                  }
                }
            }
        },
    ) { padding ->
        if (detail == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val sessionId = detail.session.id
        val totals = detail.totals
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SystemPanel(title = if (editMode) "Totals" else "Live estimate") {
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
                    if (editMode) {
                        val minutes = (((detail.session.endedAt ?: detail.session.startedAt) - detail.session.startedAt) / 60_000L).toInt()
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Workout length", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            NumberStepper(minutes.toDouble(), 5.0, "min", min = 1.0, max = 1440.0, dialogTitle = "Workout length (min)") {
                                vm.setDuration(sessionId, it.toInt())
                            }
                        }
                    }
                }
            }
            if (!editMode && detail.session.warmUpState == SessionEntity.WARM_UP_PENDING && !detail.has(Routines.WARM_UP_ID)) {
                item(key = "warmup") {
                    WarmUpCard(
                        steps = library?.let { Routines.resolve(Routines.warmUp, it) }.orEmpty(),
                        onDone = { vm.logWarmUp(sessionId) },
                        onSkip = { vm.skipWarmUp(sessionId) },
                    )
                }
            }
            if (editMode && (!detail.has(Routines.WARM_UP_ID) || !detail.has(Routines.COOL_DOWN_ID))) {
                item(key = "routines") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!detail.has(Routines.WARM_UP_ID)) {
                            OutlinedButton(onClick = { vm.logWarmUp(sessionId) }) { Text("+ Warm-up routine") }
                        }
                        if (!detail.has(Routines.COOL_DOWN_ID)) {
                            val secs = Routines.coolDownFor(detail.musclesWorked).sumOf { it.seconds }
                            OutlinedButton(onClick = { vm.logCoolDown(sessionId, secs) }) { Text("+ Cool-down routine") }
                        }
                    }
                }
            }
            if (detail.items.isEmpty()) {
                item { EmptyNote("No exercises yet. Tap \"+ Exercise\" to add some.") }
            }
            items(detail.items, key = { it.itemId }) { item ->
                ExerciseCard(
                    item = item,
                    weightKg = detail.session.bodyWeightKg,
                    onUpdate = { row -> vm.updateSet(sessionId, item.itemId, row) },
                    onSetDone = { vm.startRest(item) },
                    onAddSet = { vm.addSet(sessionId, item.itemId) },
                    onDeleteSet = { vm.deleteSet(sessionId, it) },
                    onRemove = { vm.removeExercise(sessionId, item.itemId) },
                )
            }
            if (editMode) {
                item {
                    Text(
                        "Changes save as you go. Only ticked sets count; unticked ones are removed when you leave.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        if (showMethod) {
            InfoDialog("How calories are estimated", Methods.calorieMethodText(detail.session.bodyWeightKg)) { showMethod = false }
        }
        if (confirmDiscard) {
            AlertDialog(
                onDismissRequest = { confirmDiscard = false },
                title = { Text(if (editMode) "Delete this workout?" else "Discard this workout?") },
                text = { Text("Everything logged in this workout will be deleted. This can't be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDiscard = false
                        finishing = true
                        vm.discard(sessionId, onDiscarded)
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep") } },
            )
        }
        if (confirmFinish) {
            val undone = detail.items.sumOf { i -> i.sets.count { !it.log.done } }
            val elapsedMin = ((System.currentTimeMillis() - detail.session.startedAt) / 60_000L).toInt().coerceIn(1, 24 * 60)
            var minutes by remember { mutableStateOf(elapsedMin) }
            AlertDialog(
                onDismissRequest = { confirmFinish = false },
                title = { Text(if (totals.doneSets == 0) "Nothing ticked yet" else "Finish workout?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            when {
                                totals.doneSets == 0 -> "Tick the sets you completed first. Finishing now will discard this empty workout."
                                undone > 0 -> "$undone unticked set(s) will be dropped. Only ticked sets are saved."
                                else -> "Nice work. Your summary and cool-down are next."
                            }
                        )
                        if (totals.doneSets > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("How long did you train?", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                NumberStepper(minutes.toDouble(), 5.0, "min", min = 1.0, max = 1440.0, dialogTitle = "Workout length (min)") {
                                    minutes = it.toInt().coerceIn(1, 24 * 60)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmFinish = false
                        finishing = true
                        vm.finish(sessionId, minutes.takeIf { totals.doneSets > 0 }) { id ->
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
private fun WarmUpCard(steps: List<ResolvedStep>, onDone: () -> Unit, onSkip: () -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    SystemPanel(title = "Warm-up · ${Routines.WARM_UP_MINUTES} min", accent = HunterColors.MonarchViolet, modifier = Modifier.animateContentSize()) {
        Text(
            "Prepare your body. Do these in order, then start your first exercise. Tapping done logs the routine and its calories.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { expanded = !expanded },
        )
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            RoutineList(steps, HunterColors.MonarchViolet)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onDone) { Text("Warm-up done") }
            TextButton(onClick = onSkip) { Text("Skip") }
        }
    }
}

/** Numbered list of routine steps with amounts and cues. Shared by warm-up and cool-down. */
@Composable
fun RoutineList(steps: List<ResolvedStep>, accent: androidx.compose.ui.graphics.Color) {
    steps.forEachIndexed { i, r ->
        Row(Modifier.padding(vertical = 4.dp)) {
            Text("${i + 1}.", modifier = Modifier.width(24.dp), color = accent)
            Column(Modifier.weight(1f)) {
                Row {
                    Text(r.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(r.step.amount, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text(r.step.cue, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    item: SessionItem,
    weightKg: Double,
    onUpdate: (SetRow) -> Unit,
    onSetDone: () -> Unit,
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
                        if (!row.log.done) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetDone()
                        }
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

/** Rest countdown above the workout's action bar: time left, a bar that drains, and quick adjustments. */
@Composable
private fun RestBar(rest: RestState, now: Long, onAdjust: (Int) -> Unit, onSkip: () -> Unit) {
    val leftSec = ((rest.endsAt - now + 999) / 1000).coerceAtLeast(0L)
    val fraction = (leftSec.toFloat() / rest.totalSec.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Rest · ${Fmt.clock(leftSec)}", style = MaterialTheme.typography.titleMedium, color = HunterColors.SystemBlue)
                Text(
                    "after ${rest.exerciseName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            TextButton(onClick = { onAdjust(-RestRules.STEP_SEC) }) { Text("−${RestRules.STEP_SEC}s") }
            TextButton(onClick = { onAdjust(RestRules.STEP_SEC) }) { Text("+${RestRules.STEP_SEC}s") }
            TextButton(onClick = onSkip) { Text("Skip") }
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp).height(4.dp),
            color = HunterColors.SystemBlue,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}
