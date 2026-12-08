package app.huntersystem.ui.trackers

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.ProteinDay
import app.huntersystem.data.SleepDay
import app.huntersystem.data.TargetSettings
import app.huntersystem.data.WaterDay
import app.huntersystem.domain.Food
import app.huntersystem.domain.Rating
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.Targets
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.NumberInputDialog
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

/** Quick-pick list: favourites first, then frequently logged, then the rest. */
data class FoodChoices(val all: List<Food> = emptyList(), val favourites: Set<String> = emptySet(), val frequent: List<String> = emptyList()) {
    val quickPicks: List<Food>
        get() {
            val byId = all.associateBy { it.id }
            val ordered = all.filter { it.id in favourites } + frequent.mapNotNull { byId[it] } + all
            return ordered.distinctBy { it.id }.take(8)
        }
}

/** Protein, water and sleep for one day. Used by the Today screen and the calendar's day view. */
class TrackersViewModel(private val c: AppContainer, val day: Long) : ViewModel() {
    private fun <T> Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val settings: StateFlow<TargetSettings?> = c.trackers.targets.state(null)
    val protein: StateFlow<ProteinDay?> = c.trackers.protein(day).state(null)
    val water: StateFlow<WaterDay?> = c.trackers.water(day).state(null)
    val sleep: StateFlow<SleepDay?> = c.trackers.sleep(day).state(null)
    val foods: StateFlow<FoodChoices> =
        combine(c.trackers.foods, c.trackers.favouriteFoodIds, c.trackers.frequentFoodIds) { a, f, q -> FoodChoices(a, f, q) }
            .state(FoodChoices())

    fun logFood(food: Food, servings: Double = 1.0) = viewModelScope.launch { c.trackers.logFood(day, food, servings) }
    fun deleteFood(id: Long) = viewModelScope.launch { c.trackers.deleteFoodLog(id) }
    fun setFoodProtein(food: Food, g: Double) = viewModelScope.launch { c.trackers.setFoodProtein(food, g) }
    fun addCustomFood(name: String, unit: String, g: Double) = viewModelScope.launch { c.trackers.addCustomFood(name, unit, g) }
    fun hideFood(food: Food) = viewModelScope.launch { c.trackers.hideFood(food) }
    fun setFoodFavourite(id: String, fav: Boolean) = viewModelScope.launch { c.trackers.setFoodFavourite(id, fav) }
    fun setProteinTarget(g: Int) = viewModelScope.launch { c.trackers.setProteinTarget(g) }
    fun logWater(ml: Int) = viewModelScope.launch { c.trackers.logWater(day, ml) }
    fun deleteWater(id: Long) = viewModelScope.launch { c.trackers.deleteWater(id) }
    fun setWaterTarget(ml: Int) = viewModelScope.launch { c.trackers.setWaterTarget(ml) }
    fun saveSleep(bed: Int, wake: Int) = viewModelScope.launch { c.trackers.saveSleep(day, bed, wake) }
    fun deleteSleep() = viewModelScope.launch { c.trackers.deleteSleep(day) }
}

@Composable
fun trackersViewModel(day: Long): TrackersViewModel = hunterViewModel(key = "trackers_$day") { TrackersViewModel(it, day) }

/** The enabled tracker cards for [day]. Trackers turned off in Profile are not shown. */
@Composable
fun TrackerCards(day: Long, onOpenFoods: (Long) -> Unit) {
    val vm = trackersViewModel(day)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.profile.trackProtein) ProteinCard(vm, s) { onOpenFoods(day) }
        if (s.profile.trackWater) WaterCard(vm, s)
        if (s.profile.trackSleep) SleepCard(vm)
    }
}

@Composable
private fun TrackerCard(
    title: String,
    accent: Color,
    valueText: String,
    progress: Float?,
    onInfo: () -> Unit,
    content: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = accent, modifier = Modifier.weight(1f))
                Text(valueText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onInfo) {
                    Icon(Icons.Filled.Info, contentDescription = "How is this calculated?", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f),
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Composable
private fun ProteinCard(vm: TrackersViewModel, s: TargetSettings, onMore: () -> Unit) {
    val day by vm.protein.collectAsStateWithLifecycle()
    val foods by vm.foods.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf(false) }
    val d = day ?: return
    TrackerCard(
        title = "Protein",
        accent = HunterColors.Success,
        valueText = "${Fmt.num(Math.round(d.totalG).toDouble())} / ${d.targetG} g",
        progress = if (d.targetG > 0) (d.totalG / d.targetG).toFloat() else null,
        onInfo = { info = true },
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(foods.quickPicks, key = { it.id }) { f ->
                AssistChip(onClick = { vm.logFood(f) }, label = { Text("${f.name} +${Fmt.num(f.proteinG)}g") })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onMore) { Text("All foods & today's log") }
            if (d.entries.isNotEmpty()) {
                TextButton(onClick = { vm.deleteFood(d.entries.last().id) }) { Text("Undo last") }
            }
        }
    }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text("Protein target") },
            text = { Text(Targets.proteinText(s.profile, s.proteinOverrideG), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Got it") } },
            dismissButton = {
                TextButton(onClick = {
                    info = false
                    editTarget = true
                }) { Text("Set my own") }
            },
        )
    }
    if (editTarget) {
        NumberInputDialog(
            title = "Daily protein (g), 0 = automatic",
            initial = s.proteinOverrideG.toDouble(),
            decimals = false,
            onDismiss = { editTarget = false },
            onConfirm = {
                vm.setProteinTarget(it.toInt())
                editTarget = false
            },
        )
    }
}

@Composable
private fun WaterCard(vm: TrackersViewModel, s: TargetSettings) {
    val day by vm.water.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf(false) }
    val d = day ?: return
    TrackerCard(
        title = "Water",
        accent = HunterColors.Water,
        valueText = "${litres(d.totalMl)} / ${litres(d.targetMl)} L",
        progress = if (d.targetMl > 0) d.totalMl.toFloat() / d.targetMl else null,
        onInfo = { info = true },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.logWater(Targets.GLASS_ML) }) { Text("Glass") }
            OutlinedButton(onClick = { vm.logWater(Targets.BOTTLE_ML) }) { Text("Bottle") }
            OutlinedButton(onClick = { custom = true }) { Text("ml…") }
        }
        if (d.entries.isNotEmpty()) {
            TextButton(onClick = { vm.deleteWater(d.entries.last().id) }) { Text("Undo last (${d.entries.last().ml} ml)") }
        }
    }
    if (custom) {
        NumberInputDialog(
            title = "Water (ml)",
            initial = 300.0,
            decimals = false,
            onDismiss = { custom = false },
            onConfirm = {
                vm.logWater(it.toInt().coerceIn(0, 5000))
                custom = false
            },
        )
    }
    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text("Water target") },
            text = { Text(Targets.waterText(s.profile, s.waterOverrideMl), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Got it") } },
            dismissButton = {
                TextButton(onClick = {
                    info = false
                    editTarget = true
                }) { Text("Set my own") }
            },
        )
    }
    if (editTarget) {
        NumberInputDialog(
            title = "Daily water base (ml), 0 = automatic",
            initial = s.waterOverrideMl.toDouble(),
            decimals = false,
            onDismiss = { editTarget = false },
            onConfirm = {
                vm.setWaterTarget(it.toInt())
                editTarget = false
            },
        )
    }
}

@Composable
private fun SleepCard(vm: TrackersViewModel) {
    val day by vm.sleep.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val d = day ?: return
    val r = d.result
    TrackerCard(
        title = "Sleep",
        accent = HunterColors.MonarchViolet,
        valueText = if (r == null) "—" else "${hm(r.durationMin)} · ${r.overall.label}",
        progress = null,
        onInfo = { info = true },
    ) {
        if (r != null && d.entry != null) {
            Text(
                "${clock(d.entry.bedMin)} → ${clock(d.entry.wakeMin)} · duration ${r.durationRating.label.lowercase()}, timing ${r.timingRating.label.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(r.tip, style = MaterialTheme.typography.bodyMedium, color = ratingColor(r.overall), modifier = Modifier.padding(vertical = 4.dp))
            Row {
                TextButton(onClick = { editing = true }) { Text("Edit") }
                TextButton(onClick = { vm.deleteSleep() }) { Text("Remove") }
            }
        } else {
            OutlinedButton(onClick = { editing = true }) { Text("Log last night's sleep") }
        }
    }
    if (info) InfoDialog("How sleep is rated", SleepRules.methodText()) { info = false }
    if (editing) {
        SleepDialog(
            initialBed = d.entry?.bedMin ?: (23 * 60),
            initialWake = d.entry?.wakeMin ?: (7 * 60),
            onDismiss = { editing = false },
            onSave = { bed, wake ->
                vm.saveSleep(bed, wake)
                editing = false
            },
        )
    }
}

@Composable
private fun SleepDialog(initialBed: Int, initialWake: Int, onDismiss: () -> Unit, onSave: (Int, Int) -> Unit) {
    val context = LocalContext.current
    var bed by remember { mutableStateOf(initialBed) }
    var wake by remember { mutableStateOf(initialWake) }
    fun pick(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, false).show()
    }
    val preview = SleepRules.rate(bed, wake)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Last night's sleep") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeRow("Went to sleep", bed) { pick(bed) { bed = it } }
                TimeRow("Woke up", wake) { pick(wake) { wake = it } }
                Text(
                    "${hm(preview.durationMin)} · ${preview.overall.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ratingColor(preview.overall),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(bed, wake) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TimeRow(label: String, minutes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Text(clock(minutes), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

fun ratingColor(r: Rating): Color = when (r) {
    Rating.GOOD -> HunterColors.Success
    Rating.FAIR -> HunterColors.Warning
    Rating.POOR -> HunterColors.Danger
}

fun litres(ml: Int): String = String.format(Locale.US, "%.2f", ml / 1000.0).trimEnd('0').trimEnd('.').ifEmpty { "0" }

fun hm(min: Int): String = "${min / 60} h ${String.format(Locale.US, "%02d", min % 60)} m"

/** 23:30 -> "11:30 PM" */
fun clock(minutes: Int): String {
    val h = (minutes / 60) % 24
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format(Locale.US, "%d:%02d %s", h12, m, if (h < 12) "AM" else "PM")
}

/** Small removable row used in the food and water logs. */
@Composable
fun LogRow(text: String, trailing: String, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(trailing, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Close, contentDescription = "Remove") }
    }
}
