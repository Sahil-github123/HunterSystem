package app.huntersystem.ui.rank

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.huntersystem.domain.HunterStats
import app.huntersystem.domain.StatRules
import app.huntersystem.domain.StatSheet
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.RadarAxis
import app.huntersystem.ui.components.RadarChart
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.theme.HunterColors

/** Hunter stats: a radar of six 0–100 scores for the last 28 days, with the 28 days before as a dashed outline. */
@Composable
fun StatsPanel(sheet: StatSheet, weeklyTarget: Int) {
    var selected by remember { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf(false) }
    val color = HunterColors.MonarchViolet
    SystemPanel(title = "Hunter stats · last ${sheet.days} days", accent = color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Overall ${StatRules.grade(sheet.overall)} · ${sheet.overall}", style = MaterialTheme.typography.titleLarge)
                Text("Tap a stat to see what it's made of.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { info = true }) {
                Icon(Icons.Filled.Info, contentDescription = "How stats work", tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (sheet.previous != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LegendLine(color, dashed = false)
                Text("Last ${sheet.days} days", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(10.dp))
                LegendLine(MaterialTheme.colorScheme.onSurfaceVariant, dashed = true)
                Text("${StatRules.WINDOW_DAYS} days before", style = MaterialTheme.typography.labelMedium)
            }
        }
        RadarChart(
            axes = sheet.current.map { RadarAxis(it.kind.tag, it.score, sheet.previousOf(it.kind)) },
            color = color,
            selected = selected,
            onSelect = { selected = if (selected == it) null else it },
        )
        sheet.current.forEachIndexed { i, s ->
            val prev = sheet.previousOf(s.kind)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (i == selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .clickable { selected = if (selected == i) null else i }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(s.kind.tag, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.width(40.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.kind.label, style = MaterialTheme.typography.bodyMedium)
                    if (i == selected) {
                        Text(
                            "${s.detail} · target: ${s.kind.measures}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (prev != null && prev != s.score) {
                    val up = s.score > prev
                    Text(
                        (if (up) "▲" else "▼") + "${kotlin.math.abs(s.score - prev)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (up) HunterColors.Success else HunterColors.Danger,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text("${s.score}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(32.dp))
                Text(s.grade, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(18.dp))
            }
        }
    }
    if (info) InfoDialog("How Hunter stats work", HunterStats.methodText(weeklyTarget)) { info = false }
}

@Composable
internal fun LegendLine(color: Color, dashed: Boolean) {
    Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
        drawLine(
            color,
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            strokeWidth = 2.dp.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null,
        )
    }
}
