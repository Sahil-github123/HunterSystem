package app.huntersystem.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.domain.Exercise
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.profile.RestoreFromBackup
import app.huntersystem.ui.profile.BaselineEditor
import app.huntersystem.ui.profile.BodyFields
import app.huntersystem.ui.profile.FrequencyPicker
import app.huntersystem.ui.profile.GoalPicker
import app.huntersystem.ui.profile.ProfileDraft
import app.huntersystem.ui.profile.SetupPicker
import app.huntersystem.ui.profile.SportsPicker
import app.huntersystem.ui.profile.TrackerToggles
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private enum class Step(val title: String, val subtitle: String) {
    WELCOME("", ""),
    BODY("Your body", "Used for calorie maths."),
    GOAL("Your goal", "You can change this any time in Profile."),
    FREQUENCY("How often will you train?", "Rest days are planned around this."),
    SETUP("Where do you train?", "Decides which exercises get suggested."),
    SPORTS("Favourite sports", "Up to 3. They'll be slotted into your week."),
    BASELINE("Baseline test", "What can you do comfortably right now?"),
    TRACKERS("Extra trackers", "Turn on only what you want to track."),
    DONE("", ""),
}

class OnboardingViewModel(private val c: AppContainer) : ViewModel() {
    var draft by mutableStateOf(ProfileDraft())
    var step by mutableStateOf(0)
    var showErrors by mutableStateOf(false)
    var saving by mutableStateOf(false)

    val sports: StateFlow<List<Exercise>> = c.exercises.library.map { it.sports }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun finish(onDone: () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            c.profiles.save(draft.toProfile())
            c.profiles.saveBaselines(draft.baselineList())
            onDone()
        }
    }
}

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val vm = hunterViewModel { OnboardingViewModel(it) }
    val steps = Step.entries
    val step = steps[vm.step]
    val sports by vm.sports.collectAsState()

    fun next() {
        if (step == Step.BODY && !vm.draft.bodyValid) {
            vm.showErrors = true
            return
        }
        if (vm.step < steps.lastIndex) vm.step++
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        LinearProgressIndicator(progress = { vm.step / steps.lastIndex.toFloat() }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        AnimatedContent(
            targetState = step,
            transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (s.title.isNotEmpty()) {
                    Text(s.title, style = MaterialTheme.typography.headlineMedium)
                    Text(s.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                }
                val d = vm.draft
                val set: (ProfileDraft) -> Unit = { vm.draft = it }
                when (s) {
                    Step.WELCOME -> {
                        Welcome()
                        Spacer(Modifier.height(16.dp))
                        // New phone or moving from the test build: bring everything back from a backup file.
                        RestoreFromBackup(onRestored = onFinished)
                    }
                    Step.BODY -> BodyFields(d, vm.showErrors, set)
                    Step.GOAL -> GoalPicker(d, set)
                    Step.FREQUENCY -> FrequencyPicker(d, set)
                    Step.SETUP -> SetupPicker(d, set)
                    Step.SPORTS -> SportsPicker(sports, d, set)
                    Step.BASELINE -> BaselineEditor(d, set)
                    Step.TRACKERS -> TrackerToggles(d, set)
                    Step.DONE -> Done(d.name)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.step > 0 && step != Step.DONE) {
                OutlinedButton(onClick = { vm.step-- }, modifier = Modifier.weight(1f)) { Text("Back") }
            }
            when (step) {
                Step.WELCOME -> Button(onClick = { next() }, modifier = Modifier.weight(1f)) { Text("Begin") }
                Step.DONE -> Button(onClick = { vm.finish(onFinished) }, enabled = !vm.saving, modifier = Modifier.weight(1f)) { Text("Arise") }
                else -> Button(onClick = { next() }, modifier = Modifier.weight(1f)) {
                    Text(if (step == Step.SPORTS && vm.draft.sports.isEmpty()) "Skip" else "Next")
                }
            }
        }
    }
}

@Composable
private fun Welcome() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(40.dp))
        SystemPanel(title = "System") {
            Text("A new Hunter has been detected.", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Answer a few questions to calibrate your training. It takes about a minute. " +
                    "No account, no internet: everything stays on this phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "Estimates only, not medical advice. Check with a doctor before starting a new exercise programme, " +
                "especially with injuries or health conditions. Stop if you feel pain or dizziness.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Done(name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Spacer(Modifier.height(40.dp))
        SystemPanel(title = "System", accent = HunterColors.MonarchViolet) {
            Text("Calibration complete.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Welcome, ${name.ifBlank { "Hunter" }}. Your rank starts at E. Every logged workout counts.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
