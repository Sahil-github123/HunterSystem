package app.huntersystem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.abs

/**
 * Single-series line chart over time. One hue, no legend (the title names the series), recessive grid,
 * 2 dp line, markers only on the newest and the tapped point. Tap anywhere to read the nearest value.
 * [label] formats a value for the y-axis and the readout.
 */
@Composable
fun LineChart(
    points: List<Pair<Long, Double>>,
    color: Color,
    label: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Int = 180,
) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableStateOf(points.lastIndex) }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val surface = MaterialTheme.colorScheme.surfaceContainer

    val minX = points.first().first
    val maxX = points.last().first
    val rawMin = points.minOf { it.second }
    val rawMax = points.maxOf { it.second }
    val pad = if (rawMax == rawMin) maxOf(1.0, abs(rawMax) * 0.05) else (rawMax - rawMin) * 0.12
    val minY = rawMin - pad
    val maxY = rawMax + pad

    Column(modifier) {
        val (day, value) = points[selected.coerceIn(0, points.lastIndex)]
        Text(
            "${label(value)} · ${shortDate(day)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row {
            Box(Modifier.weight(1f)) {
                Canvas(
                    Modifier.fillMaxWidth().height(height.dp).padding(vertical = 8.dp)
                        .pointerInput(points) {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat()
                                selected = points.indices.minBy { i -> abs(xFor(points[i].first, minX, maxX, w) - tap.x) }
                            }
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    fun y(v: Double) = (h - ((v - minY) / (maxY - minY)) * h).toFloat()
                    // Recessive grid: three dashed lines.
                    for (f in listOf(0f, 0.5f, 1f)) {
                        drawLine(grid, Offset(0f, h * f), Offset(w, h * f), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    }
                    val path = Path()
                    points.forEachIndexed { i, (d, v) ->
                        val p = Offset(xFor(d, minX, maxX, w), y(v))
                        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    if (points.size == 1) {
                        val (d, v) = points[0]
                        drawCircle(color, 4.dp.toPx(), Offset(xFor(d, minX, maxX, w), y(v)))
                    }
                    // Selected point: 2 dp surface ring around an 8 dp marker, plus a guide line.
                    val (sd, sv) = points[selected.coerceIn(0, points.lastIndex)]
                    val sp = Offset(xFor(sd, minX, maxX, w), y(sv))
                    drawLine(grid, Offset(sp.x, 0f), Offset(sp.x, h), strokeWidth = 1f)
                    drawCircle(surface, 6.dp.toPx(), sp)
                    drawCircle(color, 4.dp.toPx(), sp)
                }
            }
            Column(Modifier.height(height.dp).padding(start = 6.dp, top = 2.dp, bottom = 2.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                Text(label(rawMax), style = MaterialTheme.typography.labelSmall, color = ink)
                Text(label(rawMin), style = MaterialTheme.typography.labelSmall, color = ink)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(shortDate(minX), style = MaterialTheme.typography.labelSmall, color = ink, modifier = Modifier.weight(1f))
            if (maxX != minX) Text(shortDate(maxX), style = MaterialTheme.typography.labelSmall, color = ink)
        }
    }
}

private fun xFor(day: Long, minX: Long, maxX: Long, width: Float): Float =
    if (maxX == minX) width / 2f else ((day - minX).toFloat() / (maxX - minX)) * width

fun shortDate(epochDay: Long): String {
    val d = LocalDate.ofEpochDay(epochDay)
    return "${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
}
