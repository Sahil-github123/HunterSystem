package app.huntersystem.ui.today

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.huntersystem.data.TodayPlan
import app.huntersystem.domain.DayPlan
import app.huntersystem.domain.DayStatus
import app.huntersystem.domain.PlannedExercise
import app.huntersystem.domain.QuestProgress
import app.huntersystem.domain.Recommender
import app.huntersystem.domain.Retention
import app.huntersystem.domain.TrackingMode
import app.huntersystem.domain.Venue
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.theme.HunterColors

/** Today's recommended session, the week at a glance, and the buttons to start. */
@Composable
fun PlanCard(
    plan: TodayPlan,
    hasActive: Boolean,
    starting: Boolean,
    onStartPlan: () -> Unit,
    onStartEmpty: () -> Unit,
    onResume: () -> Unit,
    onVenue: (Venue) -> Unit,
) {
    var showAnyway by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    val status = plan.today.status
    val s = plan.session

    SystemPanel(title = "Today's quest", accent = HunterColors.MonarchViolet, modifier = Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeekStrip(plan.week, plan.today.epochDay, plan.quests, Modifier.weight(1f))
            IconButton(onClick = { showMethod = true }) {
                Icon(Icons.Filled.Info, contentDescription = "How your plan works", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(10.dp))

        val showSession = when (status) {
            DayStatus.TRAIN, DayStatus.SPORT -> true
            DayStatus.REST -> showAnyway
            DayStatus.DONE, DayStatus.PAST -> false
        }
        when (status) {
            DayStatus.DONE -> {
                val q = plan.quests[plan.today.epochDay]
                if (q == null || q.cleared) {
                    Text("Quest complete ✓", style = MaterialTheme.typography.titleLarge, color = HunterColors.Success)
                } else {
                    Text("Quest incomplete", style = MaterialTheme.typography.titleLarge, color = HunterColors.Warning)
                    Text(
                        "${q.done} of ${q.planned} sets cleared. Start another workout today and finish the rest to clear it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text("Next up: ${s.title} (${s.focus}).", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DayStatus.REST -> {
                Text("Rest day", style = MaterialTheme.typography.titleLarge)
                plan.restReason?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (!showAnyway && !hasActive) {
                    TextButton(onClick = { showAnyway = true }) { Text("Train anyway: ${s.title}") }
                }
            }
            DayStatus.SPORT -> {
                Text(s.title, style = MaterialTheme.typography.titleLarge, color = HunterColors.Warning)
                Text("Sport day: ${s.focus}. Play instead of lifting today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DayStatus.TRAIN, DayStatus.PAST -> {
                Text(s.title, style = MaterialTheme.typography.titleLarge)
                Text("Focus: ${s.focus}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (showSession) {
            if (plan.venueChoosable && status != DayStatus.SPORT) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Venue.entries.forEach { v ->
                        FilterChip(selected = plan.venue == v, onClick = { onVenue(v) }, label = { Text(v.label) })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.items.forEach { PlanRow(it) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "~${s.minutes} min incl. warm-up · ~${Fmt.kcal(s.kcal)} kcal (est.)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
        if (hasActive) {
            Button(onClick = onResume, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Resume workout")
            }
        } else {
            if (showSession) {
                Button(onClick = onStartPlan, enabled = !starting, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start this quest", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(onClick = onStartEmpty, enabled = !starting, modifier = Modifier.fillMaxWidth()) {
                Text("Start an empty workout")
            }
        }
    }

    if (showMethod) {
        InfoDialog("How your plan works", Recommender.methodText(plan.goal)) { showMethod = false }
    }
}

@Composable
private fun PlanRow(p: PlannedExercise) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(p.exercise.name, style = MaterialTheme.typography.bodyLarge)
            Text(p.prescription.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Text(target(p), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
}

/** "3 × 10 @ 40 kg", "3 × 12", "3 × 30 s", "20 min". */
private fun target(p: PlannedExercise): String {
    val sets = p.prescription.sets
    val first = sets.firstOrNull() ?: return ""
    return when (p.exercise.mode) {
        TrackingMode.WEIGHT_REPS -> "${sets.size} × ${first.reps}" + if (first.weightKg > 0) " @ ${Fmt.num(first.weightKg)} kg" else ""
        TrackingMode.REPS -> "${sets.size} × ${first.reps}"
        TrackingMode.HOLD -> "${sets.size} × ${first.durationSec} s"
        TrackingMode.DURATION, TrackingMode.DURATION_DISTANCE -> "${sets.sumOf { it.durationSec } / 60} min"
    }
}

private val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

/** Mon–Sun: ✓ cleared, ◐ partly done, ● planned, ★ sport, – rest, · past without a workout. */
@Composable
private fun WeekStrip(week: List<DayPlan>, today: Long, quests: Map<Long, QuestProgress>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEach { d ->
            val (mark, color) = when (d.status) {
                DayStatus.DONE ->
                    if (quests[d.epochDay]?.cleared == false) "◐" to HunterColors.Warning else "✓" to HunterColors.Success
                DayStatus.TRAIN -> "●" to MaterialTheme.colorScheme.primary
                DayStatus.SPORT -> "★" to HunterColors.Warning
                DayStatus.REST -> "–" to MaterialTheme.colorScheme.onSurfaceVariant
                DayStatus.PAST -> "·" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            val isToday = d.epochDay == today
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .size(width = 34.dp, height = 46.dp)
                    .then(if (isToday) Modifier.border(BorderStroke(1.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(8.dp)) else Modifier)
                    .padding(top = 4.dp),
            ) {
                val i = (d.epochDay - Retention.weekStart(d.epochDay)).toInt()
                Text(
                    dayLetters[i],
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                )
                Text(mark, color = color, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}
