package app.huntersystem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** One spoke of the radar: a short label, this period's value and, optionally, last period's (all 0–100). */
data class RadarAxis(val label: String, val value: Int, val previous: Int?)

/**
 * Radar (spider) chart on a 0–100 scale. The current period is a filled shape with a 2 dp outline;
 * the previous period is a dashed outline only. Rings at 25/50/75/100 are kept faint.
 * Labels sit outside each spoke in text inks. Tap near a spoke to select it ([onSelect] gets its index).
 */
@Composable
fun RadarChart(
    axes: List<RadarAxis>,
    color: Color,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Int = 260,
) {
    if (axes.size < 3) return
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val n = axes.size
    fun angle(i: Int) = -PI / 2 + 2 * PI * i / n

    Canvas(
        modifier.fillMaxWidth().height(height.dp).pointerInput(axes) {
            detectTapGestures { tap ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val a = atan2((tap.y - c.y).toDouble(), (tap.x - c.x).toDouble())
                val nearest = (0 until n).minBy { i ->
                    val d = abs(a - angle(i)) % (2 * PI)
                    minOf(d, 2 * PI - d)
                }
                onSelect(nearest)
            }
        },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f - 34.dp.toPx()
        fun point(i: Int, v: Int): Offset {
            val r = radius * v.coerceIn(0, 100) / 100f
            return Offset(center.x + (r * cos(angle(i))).toFloat(), center.y + (r * sin(angle(i))).toFloat())
        }
        fun shape(values: List<Int>) = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(point(i, v).x, point(i, v).y) else lineTo(point(i, v).x, point(i, v).y) }
            close()
        }

        // Rings and spokes.
        listOf(25, 50, 75, 100).forEach { ring ->
            drawPath(shape(List(n) { ring }), grid, style = Stroke(width = 1.dp.toPx()))
        }
        (0 until n).forEach { i -> drawLine(grid, center, point(i, 100), strokeWidth = 1.dp.toPx()) }

        // Previous period: dashed outline only.
        if (axes.all { it.previous != null }) {
            drawPath(
                shape(axes.map { it.previous!! }),
                muted.copy(alpha = 0.8f),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        }

        // Current period.
        val current = shape(axes.map { it.value })
        drawPath(current, color.copy(alpha = 0.22f))
        drawPath(current, color, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        axes.forEachIndexed { i, a ->
            val p = point(i, a.value)
            val big = i == selected
            drawCircle(surface, radius = (if (big) 7f else 5f).dp.toPx(), center = p)
            drawCircle(color, radius = (if (big) 5f else 3.5f).dp.toPx(), center = p)
        }

        // Labels: tag on top, score under it.
        axes.forEachIndexed { i, a ->
            val isSel = i == selected
            val tag = measurer.measure(a.label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSel) ink else muted))
            val num = measurer.measure("${a.value}", TextStyle(fontSize = 12.sp, color = ink))
            val outer = radius + 18.dp.toPx()
            val anchor = Offset(center.x + (outer * cos(angle(i))).toFloat(), center.y + (outer * sin(angle(i))).toFloat())
            val w = maxOf(tag.size.width, num.size.width)
            val h = tag.size.height + num.size.height
            val left = (anchor.x - w / 2f).coerceIn(0f, size.width - w)
            val top = (anchor.y - h / 2f).coerceIn(0f, size.height - h)
            drawText(tag, topLeft = Offset(left + (w - tag.size.width) / 2f, top))
            drawText(num, topLeft = Offset(left + (w - num.size.width) / 2f, top + tag.size.height))
        }
    }
}
