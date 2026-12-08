package app.huntersystem.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.huntersystem.domain.Baseline
import app.huntersystem.domain.BaselineTests
import app.huntersystem.domain.Exercise
import app.huntersystem.domain.FrequencyType
import app.huntersystem.domain.Goal
import app.huntersystem.domain.Profile
import app.huntersystem.domain.Sex
import app.huntersystem.domain.TrackingMode
import app.huntersystem.domain.TrainingSetup
import app.huntersystem.ui.components.ChoiceCard
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.NumberStepper
import kotlin.math.roundToInt

/** Editable copy of the profile. Numbers are kept as text so the user can type freely. */
data class ProfileDraft(
    val name: String = "",
    val sex: Sex = Sex.MALE,
    val age: String = "",
    val height: String = "",
    val weight: String = "",
    val goal: Goal = Goal.BUILD_MUSCLE,
    val frequencyType: FrequencyType = FrequencyType.DAYS_PER_WEEK,
    val daysPerWeek: Int = 4,
    val setup: TrainingSetup = TrainingSetup.BOTH,
    val sports: List<String> = emptyList(),
    val trackProtein: Boolean = true,
    val trackWater: Boolean = true,
    val trackSleep: Boolean = true,
    val baselines: Map<String, Baseline> = emptyMap(),
) {
    private fun num(s: String) = Profile.parseNumber(s)

    val ageError: String? get() = Profile.ageError(age)
    val heightError: String? get() = Profile.heightError(height)
    val weightError: String? get() = Profile.weightError(weight)
    val bodyValid: Boolean get() = ageError == null && heightError == null && weightError == null

    fun toProfile() = Profile(
        name = name.trim(),
        sex = sex,
        age = num(age)?.roundToInt() ?: 25,
        heightCm = num(height) ?: 170.0,
        weightKg = num(weight) ?: 70.0,
        goal = goal,
        frequencyType = frequencyType,
        daysPerWeek = daysPerWeek,
        trainingSetup = setup,
        favouriteSports = sports.take(Profile.MAX_FAVOURITE_SPORTS),
        trackProtein = trackProtein,
        trackWater = trackWater,
        trackSleep = trackSleep,
    )

    fun baselineList(): List<Baseline> = BaselineTests.forSetup(setup).map { baselines[it.exerciseId] ?: Baseline(it.exerciseId) }

    companion object {
        fun from(p: Profile, baselines: Map<String, Baseline>) = ProfileDraft(
            name = p.name,
            sex = p.sex,
            age = p.age.toString(),
            height = Fmt.num(p.heightCm),
            weight = Fmt.num(p.weightKg),
            goal = p.goal,
            frequencyType = p.frequencyType,
            daysPerWeek = p.daysPerWeek,
            setup = p.trainingSetup,
            sports = p.favouriteSports,
            trackProtein = p.trackProtein,
            trackWater = p.trackWater,
            trackSleep = p.trackSleep,
            baselines = baselines,
        )
    }
}

const val WHY_WE_ASK =
    "Why we ask: calorie estimates multiply your body weight by each activity's intensity. " +
        "Age, sex and height will be used for your daily protein and energy targets. " +
        "Everything stays on this phone."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyFields(d: ProfileDraft, showErrors: Boolean, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = d.name,
            onValueChange = { onChange(d.copy(name = it.take(24))) },
            label = { Text("Name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sex", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(48.dp))
            Sex.entries.forEach { s ->
                FilterChip(selected = d.sex == s, onClick = { onChange(d.copy(sex = s)) }, label = { Text(s.label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Age", d.age, if (showErrors) d.ageError else null, Modifier.weight(1f), decimal = false) { onChange(d.copy(age = it)) }
            NumberField("Height cm", d.height, if (showErrors) d.heightError else null, Modifier.weight(1f)) { onChange(d.copy(height = it)) }
            NumberField("Weight kg", d.weight, if (showErrors) d.weightError else null, Modifier.weight(1f)) { onChange(d.copy(weight = it)) }
        }
        Text(WHY_WE_ASK, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NumberField(label: String, value: String, error: String?, modifier: Modifier, decimal: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(5)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
fun GoalPicker(d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Goal.entries.forEach { g ->
            ChoiceCard(g.label, g.blurb, d.goal == g, onClick = { onChange(d.copy(goal = g)) })
        }
    }
}

@Composable
fun FrequencyPicker(d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChoiceCard("Every day", "7 sessions a week, with lighter days mixed in.", d.frequencyType == FrequencyType.DAILY,
            onClick = { onChange(d.copy(frequencyType = FrequencyType.DAILY)) })
        ChoiceCard("Alternate days", "Train one day, rest the next (about 4 a week).", d.frequencyType == FrequencyType.ALTERNATE,
            onClick = { onChange(d.copy(frequencyType = FrequencyType.ALTERNATE)) })
        ChoiceCard("X days per week", "Pick how many days.", d.frequencyType == FrequencyType.DAYS_PER_WEEK,
            onClick = { onChange(d.copy(frequencyType = FrequencyType.DAYS_PER_WEEK)) })
        if (d.frequencyType == FrequencyType.DAYS_PER_WEEK) {
            Text("${d.daysPerWeek} days per week", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Slider(
                value = d.daysPerWeek.toFloat(),
                onValueChange = { onChange(d.copy(daysPerWeek = it.roundToInt())) },
                valueRange = 2f..6f,
                steps = 3,
            )
        }
    }
}

@Composable
fun SetupPicker(d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TrainingSetup.entries.forEach { s ->
            ChoiceCard(s.label, s.blurb, d.setup == s, onClick = { onChange(d.copy(setup = s)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SportsPicker(sports: List<Exercise>, d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column {
        Text(
            "${d.sports.size} / ${Profile.MAX_FAVOURITE_SPORTS} picked",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            sports.forEach { s ->
                val selected = s.id in d.sports
                FilterChip(
                    selected = selected,
                    enabled = selected || d.sports.size < Profile.MAX_FAVOURITE_SPORTS,
                    onClick = { onChange(d.copy(sports = if (selected) d.sports - s.id else d.sports + s.id)) },
                    label = { Text(s.name) },
                )
            }
        }
    }
}

@Composable
fun TrackerToggles(d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ToggleRow("Protein", "Quick-pick foods and a daily protein target.", d.trackProtein) { onChange(d.copy(trackProtein = it)) }
        ToggleRow("Water", "Glass / bottle buttons and a daily target.", d.trackWater) { onChange(d.copy(trackWater = it)) }
        ToggleRow("Sleep", "Bedtime, wake time and a sleep-quality rating.", d.trackSleep) { onChange(d.copy(trackSleep = it)) }
        Text(
            "Workout tracking is always on. A tracker that is off is hidden from Today and the calendar, stores nothing new, " +
                "and never lowers your score. Turning it back on shows your earlier entries again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun BaselineEditor(d: ProfileDraft, onChange: (ProfileDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BaselineTests.forSetup(d.setup).forEach { t ->
            val b = d.baselines[t.exerciseId] ?: Baseline(t.exerciseId)
            fun put(nb: Baseline) = onChange(d.copy(baselines = d.baselines + (t.exerciseId to nb)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.label, style = MaterialTheme.typography.titleMedium)
                    Text(t.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when (t.mode) {
                    TrackingMode.HOLD -> NumberStepper(b.holdSeconds.toDouble(), 5.0, "sec", max = 600.0, dialogTitle = t.label) {
                        put(b.copy(holdSeconds = it.toInt()))
                    }
                    TrackingMode.WEIGHT_REPS -> NumberStepper(b.weightKg, 2.5, "kg", max = 400.0, decimals = true, dialogTitle = t.label) {
                        put(b.copy(weightKg = it))
                    }
                    else -> NumberStepper(b.reps.toDouble(), 1.0, "reps", max = 200.0, dialogTitle = t.label) {
                        put(b.copy(reps = it.toInt()))
                    }
                }
            }
        }
        Text(
            "Leave 0 for anything you haven't tried. These seed your first suggestions; after that the app follows what you actually log.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
