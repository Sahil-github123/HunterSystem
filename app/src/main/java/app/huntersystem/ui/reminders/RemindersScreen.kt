package app.huntersystem.ui.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.domain.Profile
import app.huntersystem.domain.ReminderKind
import app.huntersystem.domain.ReminderSchedule
import app.huntersystem.domain.ReminderSettings
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RemindersViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<ReminderSettings?> = c.reminders.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val profile: StateFlow<Profile?> = c.profiles.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(s: ReminderSettings) = viewModelScope.launch { c.reminders.save(s) }
    fun canNotify() = c.reminders.canNotify()
    fun test() = c.reminders.test()
}

private val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(onBack: () -> Unit) {
    val vm = hunterViewModel { RemindersViewModel(it) }
    val s = vm.settings.collectAsStateWithLifecycle().value
    val profile by vm.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(vm.canNotify()) }
    // Coming back from Android's settings page: check again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = vm.canNotify() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = vm.canNotify() }
    var asked by remember { mutableStateOf(false) }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !asked) {
            asked = true
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            // Already refused once: Android won't ask again, so open Hunter's notification settings.
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> onPicked(h * 60 + m) }, current / 60, current % 60, false).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reminders") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (s == null) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (s.anyOn && !allowed) {
                item {
                    SystemPanel(title = "Notifications are blocked", accent = HunterColors.Warning) {
                        Text("Hunter can't show reminders until you allow notifications.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { requestNotifications() }) { Text("Allow notifications") }
                    }
                }
            }
            items(ReminderKind.entries.toList(), key = { it.name }) { k ->
                val on = s.isOn(k)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(k.label, style = MaterialTheme.typography.titleMedium)
                                Text(k.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(checked = on, onCheckedChange = { turnOn ->
                                vm.save(s.with(k, turnOn))
                                if (turnOn && !allowed) requestNotifications()
                            })
                        }
                        if (on) {
                            when (k) {
                                ReminderKind.WORKOUT -> TimeRow("At", s.workoutMin) { pickTime(s.workoutMin) { m -> vm.save(s.copy(workoutMin = m)) } }
                                ReminderKind.PROTEIN -> TimeRow("At", s.proteinMin) { pickTime(s.proteinMin) { m -> vm.save(s.copy(proteinMin = m)) } }
                                ReminderKind.SLEEP -> TimeRow("At", s.sleepMin) { pickTime(s.sleepMin) { m -> vm.save(s.copy(sleepMin = m)) } }
                                ReminderKind.WATER -> {
                                    TimeRow("From", s.waterStartMin) { pickTime(s.waterStartMin) { m -> vm.save(s.copy(waterStartMin = m)) } }
                                    TimeRow("Until", s.waterEndMin) { pickTime(s.waterEndMin) { m -> vm.save(s.copy(waterEndMin = m)) } }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Every", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp))
                                        ReminderSettings.WATER_INTERVALS.forEach { every ->
                                            FilterChip(
                                                selected = s.waterEveryMin == every,
                                                onClick = { vm.save(s.copy(waterEveryMin = every)) },
                                                label = { Text(if (every % 60 == 0) "${every / 60} h" else "${every / 60}.5 h") },
                                            )
                                        }
                                    }
                                    Text(ReminderSchedule.waterText(s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ReminderKind.WEIGH_IN -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        dayLetters.forEachIndexed { i, d ->
                                            val sel = s.weighInDay == i + 1
                                            Box(
                                                Modifier.size(38.dp).clip(CircleShape)
                                                    .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                                                    .clickable { vm.save(s.copy(weighInDay = i + 1)) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(d, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                    TimeRow("At", s.weighInMin) { pickTime(s.weighInMin) { m -> vm.save(s.copy(weighInMin = m)) } }
                                }
                            }
                            trackerOffNote(k, profile)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = HunterColors.Warning)
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { if (allowed) vm.test() else requestNotifications() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Send a test notification")
                }
            }
            item {
                Text(
                    "Reminders stay quiet when you've already done the thing. They can arrive a few minutes late, because Android " +
                        "groups alarms to save battery. If they don't arrive at all on a Samsung phone, open Settings → Apps → Hunter → " +
                        "Battery and choose Unrestricted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun trackerOffNote(k: ReminderKind, p: Profile?): String? {
    p ?: return null
    val off = when (k) {
        ReminderKind.WATER -> !p.trackWater
        ReminderKind.PROTEIN -> !p.trackProtein
        ReminderKind.SLEEP -> !p.trackSleep
        else -> false
    }
    return if (off) "This tracker is off in your profile, so the reminder stays quiet." else null
}

@Composable
private fun TimeRow(label: String, minutes: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp))
        Text("${ReminderSchedule.clock(minutes)} ✎", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}
