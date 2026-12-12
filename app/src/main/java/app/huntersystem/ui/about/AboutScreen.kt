package app.huntersystem.ui.about

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.BuildConfig
import app.huntersystem.data.TargetSettings
import app.huntersystem.domain.Methods
import app.huntersystem.domain.Recommender
import app.huntersystem.domain.ScoreRules
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.Targets
import app.huntersystem.domain.TrackerFlags
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.nav.hunterViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class AboutViewModel(c: AppContainer) : ViewModel() {
    val targets: StateFlow<TargetSettings?> = c.trackers.targets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Open-source libraries in the app (from gradle/libs.versions.toml). All Apache License 2.0. */
private val libraries = listOf(
    "AndroidX Core, Activity, Lifecycle, Navigation" to "Google · Apache License 2.0",
    "Jetpack Compose (UI, Foundation, Material 3, Icons)" to "Google · Apache License 2.0",
    "Room (SQLite database)" to "Google · Apache License 2.0",
    "Kotlin standard library and coroutines" to "JetBrains · Apache License 2.0",
    "kotlinx.serialization" to "JetBrains · Apache License 2.0",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val vm = hunterViewModel { AboutViewModel(it) }
    val t by vm.targets.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About & Methods") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val p = t?.profile
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "Every number in the app, and exactly how it's worked out. These texts are generated from the same constants the app calculates with, so they can't fall out of date.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { SectionHeader("How it works") }
            item { Expand("Calories burned", Methods.calorieMethodText(p?.weightKg ?: 70.0)) }
            if (p != null && t != null) {
                item { Expand("Daily protein target", Targets.proteinText(p, t!!.proteinOverrideG)) }
                item { Expand("Daily water target", Targets.waterText(p, t!!.waterOverrideMl)) }
            }
            item { Expand("Sleep rating", SleepRules.methodText()) }
            item { Expand("Your plan (recommender)", Recommender.methodText(p?.goal ?: app.huntersystem.domain.Goal.BUILD_MUSCLE)) }
            item {
                Expand(
                    "Hunter Rank scoring and rivals",
                    ScoreRules.methodText(p?.sessionsPerWeekTarget ?: 4, TrackerFlags(p?.trackProtein ?: true, p?.trackWater ?: true, p?.trackSleep ?: true)),
                )
            }
            item { Expand("System challenges", app.huntersystem.domain.Challenges.methodText()) }
            item { Expand("Hunter stats (radar)", app.huntersystem.domain.HunterStats.methodText(p?.sessionsPerWeekTarget ?: 4)) }
            item { Expand("Personal records and rest timer", app.huntersystem.domain.Progress.methodText()) }
            item { SectionHeader("Disclaimers") }
            item {
                Expand(
                    "Health and fan project",
                    """
                    • All numbers (calories, targets, ratings, plans) are estimates. Real values vary from person to person.
                    • This app is not medical or nutritional advice. Consult a doctor before starting a new exercise programme, especially with injuries or health conditions.
                    • Stop exercising if you feel pain, dizziness, chest tightness or shortness of breath beyond normal effort.
                    • Hunter Rank is a personal, fan-made project. The characters and series names belong to their creators. No official art is included: badges are drawn initials, and any photos are ones you choose from your own gallery.
                    """.trimIndent(),
                    startOpen = true,
                )
            }
            item { SectionHeader("Privacy") }
            item {
                Expand(
                    "Your data stays on this phone",
                    """
                    • Stored: your profile and body stats, baseline test, workouts and sets, food/water/sleep logs, custom foods, exercises and rivals, weekly summaries, and photos you pick.
                    • Where: only in this app's private storage on this phone. No account, no ads, no analytics.
                    • The app has no internet permission, so it cannot send anything anywhere.
                    • Android's own device backup may copy the database to your Google account if you have backup turned on in phone settings.
                    • Export or delete everything: Profile → Data (Share backup, Save to file, Import, Delete all data).
                    """.trimIndent(),
                )
            }
            item { SectionHeader("App") }
            item {
                Expand(
                    "Version and licences",
                    "Hunter System ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}).\n\nOpen-source libraries:\n" +
                        libraries.joinToString("\n") { "• ${it.first}: ${it.second}" } +
                        "\n\nApache License 2.0: https://www.apache.org/licenses/LICENSE-2.0\n\n" +
                        "MET values: ${Methods.MET_SOURCE}.\n\n" +
                        "Feedback: this is a personal app. Tell the developer what to change, or edit assets/exercises.json, foods.json and rivals.json to extend it.",
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Expand(title: String, body: String, startOpen: Boolean = false) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.clickable { open = !open }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (open) "Collapse" else "Expand")
            }
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
