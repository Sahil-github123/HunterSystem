package app.huntersystem.ui.rank

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.BoardRow
import app.huntersystem.data.RankRepository
import app.huntersystem.data.RankState
import app.huntersystem.domain.Badge
import app.huntersystem.domain.RankInfo
import app.huntersystem.domain.RecapPeriod
import app.huntersystem.domain.ScoreRules
import app.huntersystem.domain.StatSheet
import app.huntersystem.domain.StatRules
import app.huntersystem.domain.Rival
import app.huntersystem.domain.Rivals
import app.huntersystem.ui.components.RadarAxis
import app.huntersystem.ui.components.RadarChart
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.huntersystem.domain.SystemEvent
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.NumberStepper
import app.huntersystem.ui.components.SectionHeader
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RankViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<RankState?> = c.ranks.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val stats: StateFlow<StatSheet?> = c.stats.sheet.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { c.ranks.initIfNeeded() }
    }

    fun markSeen() = viewModelScope.launch { c.ranks.markSeen() }

    /** Your Hunter class from the last 6 months (same rule as the Recap). */
    var hunterClass by mutableStateOf<String?>(null)
        private set

    fun loadClass() = viewModelScope.launch {
        hunterClass = c.recaps.build(RecapPeriod.LAST_6_MONTHS)?.hunterClass
    }
    fun addRival(name: String, start: Int, pace: Int) = viewModelScope.launch {
        c.ranks.addRival(name, start, pace, RIVAL_COLORS[Math.floorMod(name.hashCode(), RIVAL_COLORS.size)])
    }
    fun deleteRival(id: String) = viewModelScope.launch { c.ranks.deleteRival(id) }
    fun setPhoto(id: String, uri: android.net.Uri) = viewModelScope.launch { c.ranks.setPhoto(id, uri) }
    fun removePhoto(id: String) = c.ranks.removePhoto(id)

    companion object {
        val RIVAL_COLORS = listOf("#F43F5E", "#06B6D4", "#84CC16", "#F59E0B", "#8B5CF6", "#EC4899", "#14B8A6")
    }
}

fun hexColor(hex: String): Color = runCatching { Color(("FF" + hex.removePrefix("#")).toLong(16)) }.getOrDefault(Color.Gray)

/** Rank colours are bright for the dark theme; on the light theme they're darkened so text stays readable. */
fun rankColor(r: RankInfo): Color = Color(r.tier.color).let { if (HunterColors.light) androidx.compose.ui.graphics.lerp(it, Color.Black, 0.35f) else it }

@Composable
fun RankScreen(onOpenRecap: () -> Unit) {
    val vm = hunterViewModel { RankViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    // Recompute the class when your XP changes (i.e. after you log something).
    LaunchedEffect(st?.score?.total) { vm.loadClass() }
    var info by remember { mutableStateOf(false) }
    var openRow by remember { mutableStateOf<BoardRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    // Whose photo the gallery picker is for: your own ("me") or a rival's id.
    var photoFor by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = photoFor
        if (uri != null && id != null) vm.setPhoto(id, uri)
        photoFor = null
    }
    val pickPhoto = { id: String ->
        photoFor = id
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hunter Rank", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { info = true }) { Icon(Icons.Filled.Info, contentDescription = "How scoring works", tint = MaterialTheme.colorScheme.primary) }
            }
        }
        val s = st ?: return@LazyColumn
        item {
            val me = s.board.first { it.isMe }
            StatusPanel(s, vm.hunterClass, rememberPhoto(me.photo, s.photoVersion), onSetPhoto = { pickPhoto(RankRepository.ME) }, onRemovePhoto = if (me.photo != null) ({ vm.removePhoto(RankRepository.ME) }) else null)
        }
        if (s.events.isNotEmpty()) {
            item { SystemMessages(s.events, vm::markSeen) }
        }
        stats?.let { sheet -> item(key = "stats") { StatsPanel(sheet, s.profile.sessionsPerWeekTarget) } }
        item {
            OutlinedButton(onClick = onOpenRecap, modifier = Modifier.fillMaxWidth()) { Text("View your Recap: last 6 months · this year") }
        }
        item { SectionHeader("Leaderboard · tap anyone for their stats") }
        items(s.board, key = { it.id }) { row ->
            val pos = s.board.indexOf(row) + 1
            BoardItem(pos, row, rememberPhoto(row.photo, s.photoVersion)) { openRow = row }
        }
        item {
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Add a custom rival") }
        }
        item { SectionHeader("Badges · ${s.badges.count { it.earned }} / ${s.badges.size}") }
        items(s.badges.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { BadgeCard(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Fan-made personal project. Characters belong to their creators; badges are initials, not official art.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    val s = st
    if (info && s != null) {
        InfoDialog("How scoring works", ScoreRules.methodText(s.profile.sessionsPerWeekTarget, s.flags)) { info = false }
    }
    openRow?.let { row ->
        RivalDialog(
            row, s?.score?.pacePerWeek ?: 0, stats,
            onSetPhoto = { openRow = null; pickPhoto(row.id) },
            onRemovePhoto = { vm.removePhoto(row.id); openRow = null },
            onDelete = { vm.deleteRival(row.id); openRow = null },
        ) { openRow = null }
    }
    if (adding) {
        AddRivalDialog(onDismiss = { adding = false }) { name, start, pace ->
            vm.addRival(name, start, pace)
            adding = false
        }
    }
}

@Composable
private fun StatusPanel(s: RankState, hunterClass: String?, avatar: ImageBitmap?, onSetPhoto: () -> Unit, onRemovePhoto: (() -> Unit)?) {
    val me = s.me
    val color = rankColor(me)
    SystemPanel(title = "[SYSTEM] Hunter status", accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.clickable(onClick = onSetPhoto)) {
                    PersonBadge(s.profile.displayName, color, 72, avatar)
                    Icon(
                        Icons.Filled.Edit, contentDescription = "Set photo",
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).size(22.dp).clip(RoundedCornerShape(11.dp)).background(color).padding(4.dp),
                    )
                }
                TextButton(onClick = onRemovePhoto ?: onSetPhoto) { Text(if (onRemovePhoto != null) "Remove photo" else "Set photo", style = MaterialTheme.typography.labelMedium) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(me.label, style = MaterialTheme.typography.headlineMedium, color = color, fontWeight = FontWeight.Black)
                Text(me.tier.title, style = MaterialTheme.typography.titleMedium)
                hunterClass?.let { Text("Class: $it", style = MaterialTheme.typography.bodyMedium, color = HunterColors.Warning) }
                Text("${"%,d".format(me.xp)} XP", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RankEmblem(me, 64)
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress = { me.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = color)
        Spacer(Modifier.height(4.dp))
        Text(
            me.nextAt?.let { "${"%,d".format(it - me.xp)} XP to ${app.huntersystem.domain.Ranks.of(it).label}" } ?: "Highest rank reached.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("today", "+${s.score.todayXp}")
            Stat("this week", "${s.score.thisWeekXp} XP")
            Stat("pace", "${s.score.pacePerWeek}/wk")
            Stat("week streak", "${s.score.weekStreak}")
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BoardItem(pos: Int, row: BoardRow, avatar: ImageBitmap?, onClick: () -> Unit) {
    val bg = if (row.isMe) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = bg), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#$pos", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp))
            PersonBadge(row.name, hexColor(row.color), 42, avatar)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleSmall, fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("%,d XP".format(row.xp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${row.rank.label}" + if (row.gainToday > 0) " · +${row.gainToday} today" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = rankColor(row.rank),
                )
            }
            Spacer(Modifier.width(8.dp))
            RankEmblem(row.rank, 30)
        }
    }
}

@Composable
private fun BadgeCard(b: Badge, modifier: Modifier) {
    val c = if (b.earned) HunterColors.MonarchViolet else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, c.copy(alpha = if (b.earned) 0.7f else 0.2f), RoundedCornerShape(12.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Medal(b.earned, HunterColors.Warning)
            Spacer(Modifier.width(8.dp))
            Text(b.name, style = MaterialTheme.typography.titleSmall, color = if (b.earned) c else MaterialTheme.colorScheme.onSurface)
        }
        Text(b.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!b.earned) Text(b.progress, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Rank-ups and overtakes since you last looked, in the "system window" style. Used on Rank and Today. */
@Composable
fun SystemMessages(events: List<SystemEvent>, onDismiss: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(if (shown) 1f else 0.85f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "sys")
    SystemPanel(title = "[SYSTEM] New message", accent = HunterColors.Warning, modifier = Modifier.scale(scale)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            events.forEach { e ->
                when (e) {
                    is SystemEvent.RankUp -> {
                        Text("Rank up! ${e.from} → ${e.to.label}", style = MaterialTheme.typography.titleLarge, color = rankColor(e.to), fontWeight = FontWeight.Black)
                        Text("Title earned: ${e.to.tier.title}", style = MaterialTheme.typography.bodyMedium)
                    }
                    is SystemEvent.Passed -> EventLine("You passed ${e.rival.name}.", e.rival.onPassed, e.rival.name, e.rival.color)
                    is SystemEvent.PassedBy -> EventLine("${e.rival.name} passed you.", e.rival.onPassing, e.rival.name, e.rival.color)
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Got it") }
        }
    }
}

@Composable
private fun EventLine(headline: String, line: String, name: String, color: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PersonBadge(name, hexColor(color), 36, null)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(headline, style = MaterialTheme.typography.titleSmall)
            if (line.isNotBlank()) Text("“$line”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RivalDialog(
    row: BoardRow,
    myPace: Int,
    mine: StatSheet?,
    onSetPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val r = row.rival
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r == null) {
                    Text("That's you. Your pace is $myPace XP a week over the last ${ScoreRules.PACE_DAYS} days.")
                    if (mine != null) {
                        RadarChart(
                            axes = mine.current.map { RadarAxis(it.kind.tag, it.score, null) },
                            color = HunterColors.MonarchViolet,
                            selected = null,
                            onSelect = {},
                            height = 220,
                        )
                        Text("Your Hunter stats for the last ${mine.days} days. Overall ${StatRules.grade(mine.overall)} · ${mine.overall}.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    RivalRadar(r, row.name, mine)
                    if (r.series.isNotBlank()) Text(r.series, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.blurb.isNotBlank()) Text(r.blurb)
                    Text("Rank ${row.rank.label} · ${"%,d".format(row.xp)} XP")
                    Text("Pace: ${r.xpPerWeek} XP a week · head start ${"%,d".format(r.startXp)} XP", style = MaterialTheme.typography.bodySmall)
                    Text(
                        when (val w = row.catchWeeks) {
                            0 -> "You're ahead. Keep it that way."
                            null -> "At your current pace ($myPace/wk) you're not gaining on them yet."
                            else -> "At your current pace ($myPace/wk) you pass them in about $w week${if (w == 1) "" else "s"}."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = HunterColors.Warning,
                    )
                }
                Row {
                    TextButton(onClick = onSetPhoto) { Text(if (row.photo != null) "Change photo" else "Set photo") }
                    if (row.photo != null) TextButton(onClick = onRemovePhoto) { Text("Remove photo") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { if (r?.custom == true) TextButton(onClick = onDelete) { Text("Delete rival", color = MaterialTheme.colorScheme.error) } },
    )
}

@Composable
private fun AddRivalDialog(onDismiss: () -> Unit, onAdd: (String, Int, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pace by remember { mutableStateOf(700) }
    var start by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a rival") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, label = { Text("Name") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("XP per week", modifier = Modifier.weight(1f))
                    NumberStepper(pace.toDouble(), 50.0, "", min = 0.0, max = 5000.0, dialogTitle = "XP per week") { pace = it.toInt() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Head start XP", modifier = Modifier.weight(1f))
                    NumberStepper(start.toDouble(), 500.0, "", min = 0.0, max = 200_000.0, dialogTitle = "Head start XP") { start = it.toInt() }
                }
                Text(
                    "For reference: 4 solid workouts a week with trackers on is roughly 900–1,200 XP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(name, start, pace) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The character's stat profile (filled, in their colour) with yours as a dashed outline for comparison. */
@Composable
private fun RivalRadar(r: Rival, name: String, mine: StatSheet?) {
    val theirs = Rivals.statsOf(r)
    // Compare on the stats you have (Vitality is hidden when all your trackers are off).
    val kinds = mine?.current?.map { it.kind } ?: theirs.keys.toList()
    var selected by remember { mutableStateOf<Int?>(null) }
    val color = hexColor(r.color).let { if (HunterColors.light) androidx.compose.ui.graphics.lerp(it, Color.Black, 0.25f) else it }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LegendLine(color, dashed = false)
        Text(name, style = MaterialTheme.typography.labelMedium)
        if (mine != null) {
            Spacer(Modifier.width(10.dp))
            LegendLine(MaterialTheme.colorScheme.onSurfaceVariant, dashed = true)
            Text("You", style = MaterialTheme.typography.labelMedium)
        }
    }
    RadarChart(
        axes = kinds.map { k -> RadarAxis(k.tag, theirs.getValue(k), mine?.scoreOf(k)) },
        color = color,
        selected = selected,
        onSelect = { selected = if (selected == it) null else it },
        height = 220,
    )
    selected?.let { i ->
        val k = kinds[i]
        val me = mine?.scoreOf(k)
        Text(
            "${k.label}: $name ${theirs.getValue(k)}" + (me?.let { " · you $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (r.custom) {
        Text("Custom rivals get an even profile from their pace.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun StatSheet.scoreOf(k: app.huntersystem.domain.StatKind): Int? = current.firstOrNull { it.kind == k }?.score
