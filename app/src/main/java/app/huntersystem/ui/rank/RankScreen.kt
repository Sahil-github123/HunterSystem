package app.huntersystem.ui.rank

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.BoardRow
import app.huntersystem.data.RankState
import app.huntersystem.domain.Badge
import app.huntersystem.domain.RankInfo
import app.huntersystem.domain.ScoreRules
import app.huntersystem.domain.SystemEvent
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.InitialBadge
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

    init {
        viewModelScope.launch { c.ranks.initIfNeeded() }
    }

    fun markSeen() = viewModelScope.launch { c.ranks.markSeen() }
    fun addRival(name: String, start: Int, pace: Int) = viewModelScope.launch {
        c.ranks.addRival(name, start, pace, RIVAL_COLORS[Math.floorMod(name.hashCode(), RIVAL_COLORS.size)])
    }
    fun deleteRival(id: String) = viewModelScope.launch { c.ranks.deleteRival(id) }
    fun setAvatar(uri: android.net.Uri) = viewModelScope.launch { c.ranks.setAvatar(uri) }
    fun removeAvatar() = c.ranks.removeAvatar()
    fun avatar(): ImageBitmap? = c.ranks.avatarPath()?.let { f -> BitmapFactory.decodeFile(f.path)?.asImageBitmap() }

    companion object {
        val RIVAL_COLORS = listOf("#F43F5E", "#06B6D4", "#84CC16", "#F59E0B", "#8B5CF6", "#EC4899", "#14B8A6")
    }
}

fun hexColor(hex: String): Color = runCatching { Color(("FF" + hex.removePrefix("#")).toLong(16)) }.getOrDefault(Color.Gray)

fun rankColor(r: RankInfo): Color = Color(r.tier.color)

@Composable
fun RankScreen() {
    val vm = hunterViewModel { RankViewModel(it) }
    val st by vm.state.collectAsStateWithLifecycle()
    var info by remember { mutableStateOf(false) }
    var openRow by remember { mutableStateOf<BoardRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    var avatarMenu by remember { mutableStateOf(false) }
    val avatar = remember(st?.avatarVersion) { vm.avatar() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.setAvatar(uri) }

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
            StatusPanel(s, avatar) { avatarMenu = true }
        }
        if (s.events.isNotEmpty()) {
            item { SystemMessages(s.events, vm::markSeen) }
        }
        item { SectionHeader("Leaderboard") }
        items(s.board, key = { it.id }) { row ->
            val pos = s.board.indexOf(row) + 1
            BoardItem(pos, row, if (row.isMe) avatar else null) { openRow = row }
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
        RivalDialog(row, s?.score?.pacePerWeek ?: 0, onDelete = { vm.deleteRival(row.id); openRow = null }) { openRow = null }
    }
    if (adding) {
        AddRivalDialog(onDismiss = { adding = false }) { name, start, pace ->
            vm.addRival(name, start, pace)
            adding = false
        }
    }
    if (avatarMenu) {
        AlertDialog(
            onDismissRequest = { avatarMenu = false },
            title = { Text("Your avatar") },
            text = { Text("Pick a photo from your gallery. A small square copy is kept inside the app.") },
            confirmButton = {
                TextButton(onClick = {
                    avatarMenu = false
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose photo") }
            },
            dismissButton = {
                if (avatar != null) TextButton(onClick = { vm.removeAvatar(); avatarMenu = false }) { Text("Remove") }
                else TextButton(onClick = { avatarMenu = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun Avatar(image: ImageBitmap?, name: String, color: Color, size: Int, onClick: (() -> Unit)? = null) {
    val m = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    if (image != null) {
        Image(
            image, contentDescription = "Avatar",
            contentScale = ContentScale.Crop,
            modifier = m.size(size.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, color, RoundedCornerShape(12.dp)),
        )
    } else {
        Box(m) { InitialBadge(name, color, size) }
    }
}

@Composable
private fun StatusPanel(s: RankState, avatar: ImageBitmap?, onAvatar: () -> Unit) {
    val me = s.me
    val color = rankColor(me)
    SystemPanel(title = "[SYSTEM] Hunter status", accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(avatar, s.profile.displayName, color, 64, onAvatar)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(me.label, style = MaterialTheme.typography.displaySmall, color = color, fontWeight = FontWeight.Black)
                Text(me.tier.title, style = MaterialTheme.typography.titleMedium)
                Text("${"%,d".format(me.xp)} XP", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            Avatar(avatar, row.name, hexColor(row.color), 40)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleSmall, fontWeight = if (row.isMe) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(row.rank.label, style = MaterialTheme.typography.titleSmall, color = rankColor(row.rank), fontWeight = FontWeight.Bold)
                Text("%,d".format(row.xp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
        Text((if (b.earned) "◆ " else "◇ ") + b.name, style = MaterialTheme.typography.titleSmall, color = if (b.earned) c else MaterialTheme.colorScheme.onSurface)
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
        InitialBadge(name, hexColor(color), 36)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(headline, style = MaterialTheme.typography.titleSmall)
            if (line.isNotBlank()) Text("“$line”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RivalDialog(row: BoardRow, myPace: Int, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val r = row.rival
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r == null) {
                    Text("That's you. Your pace is $myPace XP a week over the last ${ScoreRules.PACE_DAYS} days.")
                } else {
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
