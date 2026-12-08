package app.huntersystem.ui.train

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.ExerciseRepository
import app.huntersystem.domain.CalorieCalculator
import app.huntersystem.domain.Exercise
import app.huntersystem.domain.ExerciseLibrary
import app.huntersystem.domain.Methods
import app.huntersystem.domain.Muscle
import app.huntersystem.domain.Section
import app.huntersystem.domain.TrackingMode
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.InitialBadge
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.components.sectionColor
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PickerData(
    val library: ExerciseLibrary? = null,
    val favourites: Set<String> = emptySet(),
    val frequent: List<String> = emptyList(),
    val bodyWeightKg: Double = 70.0,
)

class PickerViewModel(private val c: AppContainer) : ViewModel() {
    val data: StateFlow<PickerData> = combine(
        c.exercises.library, c.exercises.favouriteIds, c.exercises.frequentIds, c.profiles.profile,
    ) { lib, fav, freq, profile ->
        PickerData(lib, fav, freq, profile?.weightKg ?: 70.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerData())

    fun toggleFavourite(id: String, isFav: Boolean) = viewModelScope.launch { c.exercises.setFavourite(id, !isFav) }

    /** [targetSessionId] < 0 means the live workout (started if needed). */
    fun addToSession(ids: List<String>, targetSessionId: Long, onDone: () -> Unit) = viewModelScope.launch {
        val sessionId = if (targetSessionId >= 0) targetSessionId else c.workouts.startOrResume()
        c.workouts.addExercises(sessionId, ids)
        onDone()
    }

    fun createCustom(name: String, section: Section, muscle: Muscle, met: Double) = viewModelScope.launch {
        c.exercises.addCustom(name, section, muscle, met)
    }
}

/**
 * Exercise library. In add mode, tapping rows selects them and "Add (n)" puts them in the active workout.
 * In browse mode (from the Train tab), tapping a row shows its details and calorie maths.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(addMode: Boolean, targetSessionId: Long, onBack: () -> Unit, onAdded: () -> Unit) {
    val vm = hunterViewModel { PickerViewModel(it) }
    val data by vm.data.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var section by remember { mutableStateOf<Section?>(null) }
    val selected = remember { mutableStateListOf<String>() }
    var details by remember { mutableStateOf<Exercise?>(null) }
    var creating by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (addMode) "Add exercises" else "Exercise library") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { TextButton(onClick = { creating = true }) { Text("Create") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (addMode) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Button(
                        onClick = {
                            adding = true
                            vm.addToSession(selected.toList(), targetSessionId, onAdded)
                        },
                        enabled = selected.isNotEmpty() && !adding,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
                    ) { Text("Add (${selected.size})") }
                }
            }
        },
    ) { padding ->
        val lib = data.library
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, muscle or equipment") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { FilterChip(selected = section == null, onClick = { section = null }, label = { Text("All") }) }
                items(Section.entries) { s ->
                    FilterChip(selected = section == s, onClick = { section = if (section == s) null else s }, label = { Text(s.label) })
                }
            }
            if (lib == null) return@Column

            val showGroups = query.isBlank() && section == null
            fun onRowClick(e: Exercise) {
                if (addMode) {
                    if (e.id in selected) selected.remove(e.id) else selected.add(e.id)
                } else details = e
            }

            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                if (showGroups) {
                    val frequent = data.frequent.mapNotNull { lib[it] }
                    if (frequent.isNotEmpty()) {
                        item(key = "h_freq") { SectionHeader("Frequently done") }
                        item(key = "freq_row") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(frequent, key = { "fq_" + it.id }) { e ->
                                    FrequentChip(e, e.id in selected) { onRowClick(e) }
                                }
                            }
                        }
                    }
                    val favs = lib.exercises.filter { it.id in data.favourites }
                    if (favs.isNotEmpty()) {
                        item(key = "h_fav") { SectionHeader("Favourites") }
                        items(favs, key = { "fav_" + it.id }) { e ->
                            ExerciseRow(e, true, e.id in selected, addMode, { vm.toggleFavourite(e.id, true) }) { onRowClick(e) }
                        }
                    }
                    Section.entries.forEach { s ->
                        val list = lib.section(s)
                        item(key = "h_${s.name}") { SectionHeader("${s.label} · ${list.size}") }
                        items(list, key = { "all_" + it.id }) { e ->
                            val fav = e.id in data.favourites
                            ExerciseRow(e, fav, e.id in selected, addMode, { vm.toggleFavourite(e.id, fav) }) { onRowClick(e) }
                        }
                    }
                } else {
                    val results = lib.search(query, section)
                    item(key = "h_results") { SectionHeader("${results.size} exercises") }
                    items(results, key = { "res_" + it.id }) { e ->
                        val fav = e.id in data.favourites
                        ExerciseRow(e, fav, e.id in selected, addMode, { vm.toggleFavourite(e.id, fav) }) { onRowClick(e) }
                    }
                }
            }
        }
    }

    details?.let { e -> ExerciseDetailsDialog(e, data.bodyWeightKg) { details = null } }
    if (creating) {
        CreateExerciseDialog(
            onDismiss = { creating = false },
            onCreate = { name, s, m, met ->
                vm.createCustom(name, s, m, met)
                creating = false
            },
        )
    }
}

@Composable
private fun ExerciseRow(
    e: Exercise,
    favourite: Boolean,
    selected: Boolean,
    addMode: Boolean,
    onToggleFavourite: () -> Unit,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InitialBadge(e.name, sectionColor(e.section))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${e.equipment.label} · ${e.musclesLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (addMode && selected) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = accent)
        }
        IconButton(onClick = onToggleFavourite) {
            Icon(
                if (favourite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
                tint = if (favourite) HunterColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FrequentChip(e: Exercise, selected: Boolean, onClick: () -> Unit) {
    val color = sectionColor(e.section)
    Column(
        Modifier
            .width(110.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else color.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        InitialBadge(e.name, color, size = 32)
        Spacer(Modifier.height(6.dp))
        Text(e.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ExerciseDetailsDialog(e: Exercise, weightKg: Double, onDismiss: () -> Unit) {
    val ref = when (e.metRef) {
        "custom" -> "set by you"
        "est" -> "estimated (no Compendium entry)"
        else -> "Compendium code ${e.metRef}"
    }
    val example = when (e.mode) {
        TrackingMode.REPS, TrackingMode.WEIGHT_REPS ->
            "3 sets of 10 ≈ ${Fmt.kcal(CalorieCalculator.kcal(e.met, weightKg, 3 * (10 * Methods.SECONDS_PER_REP + Methods.REST_SECONDS_PER_SET)))} kcal"
        TrackingMode.HOLD ->
            "3 × 30 s ≈ ${Fmt.kcal(CalorieCalculator.kcal(e.met, weightKg, 3 * (30 + Methods.REST_SECONDS_PER_SET)))} kcal"
        else -> "30 minutes ≈ ${Fmt.kcal(CalorieCalculator.kcal(e.met, weightKg, 1800))} kcal"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Section: ${e.section.label}")
                Text("Main muscles: ${e.musclesLabel}")
                if (e.secondaryMuscles.isNotEmpty()) Text("Also works: ${e.secondaryMuscles.joinToString(", ") { it.label }}")
                Text("Equipment: ${e.equipment.label}")
                Text("MET: ${Fmt.num(e.met)} ($ref)")
                if (e.speedMets.isNotEmpty()) Text("Log distance too and the MET is picked by your speed.")
                Text("At ${Fmt.num(weightKg)} kg: $example (estimate)", color = HunterColors.Warning)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CreateExerciseDialog(onDismiss: () -> Unit, onCreate: (String, Section, Muscle, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var section by remember { mutableStateOf(Section.BODYWEIGHT) }
    var muscle by remember { mutableStateOf(Muscle.CHEST) }
    var metText by remember { mutableStateOf(Fmt.num(ExerciseRepository.defaultMetFor(Section.BODYWEIGHT))) }
    val met = metText.replace(',', '.').toDoubleOrNull()
    val valid = name.isNotBlank() && met != null && met in 1.0..25.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create exercise") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                }
                item { Text("Section", style = MaterialTheme.typography.labelLarge) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Section.entries.forEach { s ->
                            FilterChip(selected = section == s, onClick = {
                                section = s
                                metText = Fmt.num(ExerciseRepository.defaultMetFor(s))
                            }, label = { Text(s.label) })
                        }
                    }
                }
                item {
                    Text(
                        when (section) {
                            Section.BODYWEIGHT -> "Logged as sets × reps."
                            Section.GYM -> "Logged as sets × reps × kg."
                            Section.CARDIO_SPORTS -> "Logged as minutes (+ optional km)."
                            Section.WARMUP_STRETCH -> "Logged as seconds held."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { Text("Main muscle", style = MaterialTheme.typography.labelLarge) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Muscle.entries.forEach { m ->
                            FilterChip(selected = muscle == m, onClick = { muscle = m }, label = { Text(m.label) })
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = metText,
                        onValueChange = { metText = it.take(5) },
                        label = { Text("MET (intensity, 1–25)") },
                        singleLine = true,
                        isError = met == null || met !in 1.0..25.0,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                item {
                    Text(
                        "Default MET is a typical value for the section. Look up a closer one at pacompendium.com if you like.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { if (met != null) onCreate(name, section, muscle, met) }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
