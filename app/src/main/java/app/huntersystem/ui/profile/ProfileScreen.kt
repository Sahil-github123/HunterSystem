package app.huntersystem.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.BuildConfig
import app.huntersystem.domain.Exercise
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(private val c: AppContainer) : ViewModel() {
    var draft by mutableStateOf<ProfileDraft?>(null)
    var saved by mutableStateOf(false)
    var showErrors by mutableStateOf(false)

    val sports: StateFlow<List<Exercise>> = c.exercises.library.map { it.sports }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val libraryCount: StateFlow<Pair<Int, Int>> = c.exercises.library.map { lib -> lib.exercises.size to lib.exercises.count { it.custom } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0 to 0)

    init {
        // Reload the form at start and whenever a backup import or delete-all replaced the data underneath it.
        viewModelScope.launch {
            c.data.generation.collect {
                val p = c.profiles.profile.first()
                draft = p?.let { ProfileDraft.from(it, c.profiles.baselinesNow()) }
                showErrors = false
                saved = false
            }
        }
    }

    fun update(d: ProfileDraft) {
        draft = d
        saved = false
    }

    fun save() {
        val d = draft ?: return
        if (!d.bodyValid) {
            showErrors = true
            return
        }
        viewModelScope.launch {
            c.profiles.save(d.toProfile())
            c.profiles.saveBaselines(d.baselineList())
            saved = true
        }
    }
}

@Composable
fun ProfileScreen(
    onOpenAbout: () -> Unit,
    onOpenRecap: () -> Unit,
    onOpenReminders: () -> Unit,
    onDataReset: (hasProfile: Boolean) -> Unit,
) {
    val vm = hunterViewModel { ProfileViewModel(it) }
    val sports by vm.sports.collectAsStateWithLifecycle()
    val counts by vm.libraryCount.collectAsStateWithLifecycle()
    val d = vm.draft

    LaunchedEffect(vm.saved) {
        if (vm.saved) {
            kotlinx.coroutines.delay(2000)
            vm.saved = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("Profile", style = MaterialTheme.typography.headlineLarge) }
        if (d == null) return@LazyColumn
        val set: (ProfileDraft) -> Unit = vm::update
        item { SectionHeader("Body") }
        item { BodyFields(d, vm.showErrors, set) }
        item { SectionHeader("Goal") }
        item { GoalPicker(d, set) }
        item { SectionHeader("Training frequency") }
        item { FrequencyPicker(d, set) }
        item { SectionHeader("Where you train") }
        item { SetupPicker(d, set) }
        item { SectionHeader("Favourite sports") }
        item { SportsPicker(sports, d, set) }
        item { SectionHeader("Trackers") }
        item { TrackerToggles(d, set) }
        item { SectionHeader("Baseline") }
        item { BaselineEditor(d, set) }
        item {
            Spacer(Modifier.height(12.dp))
            Button(onClick = vm::save, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (vm.saved) "Saved ✓" else "Save changes")
            }
            if (vm.showErrors && !d.bodyValid) {
                Text("Check the body fields above.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SectionHeader("Data") }
        item { DataPanel(onReset = onDataReset) }
        item { SectionHeader("Appearance") }
        item { AppearanceRow() }
        item { SectionHeader("Reminders") }
        item {
            OutlinedButton(onClick = onOpenReminders, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Workout, water, protein, sleep & weigh-in reminders")
            }
        }
        item { SectionHeader("About") }
        item {
            SystemPanel(title = "Hunter System v${BuildConfig.VERSION_NAME}", accent = HunterColors.MonarchViolet) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exercise library: ${counts.first} exercises (${counts.second} custom).", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Privacy: no account, and the app has no internet permission. Everything is stored only on this phone. " +
                            "Android's own device backup may copy it to your Google account if you have backup turned on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "All numbers are estimates, not medical or nutritional advice. Consult a doctor before starting a new programme, " +
                            "especially with injuries or health conditions. Stop if you feel pain or dizziness.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) { Text("About & Methods") }
                    OutlinedButton(onClick = onOpenRecap, modifier = Modifier.fillMaxWidth()) { Text("Your Recap") }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

}
