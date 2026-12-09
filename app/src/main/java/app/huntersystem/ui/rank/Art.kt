package app.huntersystem.ui.rank

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.huntersystem.domain.RankInfo
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Original, code-drawn artwork for Hunter Rank: no images are bundled or copied. */

/** Loads a saved photo; [version] changes whenever photos are set or removed. */
@Composable
fun rememberPhoto(file: File?, version: Int): ImageBitmap? = remember(file?.path, version) {
    file?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
}

/** Two initials, e.g. "Satoru Gojo" -> "SG", "Saitama" -> "SA". */
fun initials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first()}${parts.last().first()}".uppercase()
    }
}

private fun hexPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 6) {
        val a = PI / 3 * i - PI / 2
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Hexagon emblem with the rank letter, glowing in the tier colour. */
@Composable
fun RankEmblem(rank: RankInfo, size: Int) {
    val color = Color(rank.tier.color)
    val letter = when (rank.tier.code) {
        "National" -> "N"
        "Monarch" -> "M"
        else -> rank.tier.code
    }
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val r = min(this.size.width, this.size.height) / 2f
            val c = center
            drawPath(hexPath(c.x, c.y, r * 0.98f), Brush.radialGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.08f)), c, r))
            drawPath(hexPath(c.x, c.y, r * 0.98f), color, style = Stroke(width = r * 0.08f))
            drawPath(hexPath(c.x, c.y, r * 0.72f), color.copy(alpha = 0.5f), style = Stroke(width = r * 0.03f))
        }
        Text(letter, color = color, fontWeight = FontWeight.Black, fontSize = (size * 0.42f).sp)
    }
}

/** Round badge for a person: their photo if set, else gradient + initials in their colour. */
@Composable
fun PersonBadge(name: String, color: Color, size: Int, photo: ImageBitmap?) {
    if (photo != null) {
        Box(Modifier.size(size.dp)) {
            Image(photo, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp).clip(CircleShape))
            Canvas(Modifier.size(size.dp)) { drawCircle(color, radius = this.size.minDimension / 2f - 1f, style = Stroke(width = 3f)) }
        }
        return
    }
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val r = this.size.minDimension / 2f
            drawCircle(Brush.linearGradient(listOf(color.copy(alpha = 0.55f), Color(0xFF0B0B14)), Offset.Zero, Offset(this.size.width, this.size.height)), r)
            drawCircle(color, r - 1.5f, style = Stroke(width = 3f))
            // A small "aura" arc gives each badge a bit of energy.
            drawArc(color.copy(alpha = 0.6f), startAngle = -60f, sweepAngle = 120f, useCenter = false, topLeft = Offset(r * 0.18f, r * 0.18f), size = androidx.compose.ui.geometry.Size(r * 1.64f, r * 1.64f), style = Stroke(width = 2f))
        }
        Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size * 0.34f).sp)
    }
}

/** Medal for an achievement badge: lit when earned, dim outline when not. */
@Composable
fun Medal(earned: Boolean, color: Color, size: Int = 36) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val h = this.size.height
        val ribbon = if (earned) color.copy(alpha = 0.8f) else dim
        // ribbon tails
        val left = Path().apply { moveTo(w * 0.30f, 0f); lineTo(w * 0.45f, 0f); lineTo(w * 0.52f, h * 0.45f); lineTo(w * 0.37f, h * 0.45f); close() }
        val right = Path().apply { moveTo(w * 0.70f, 0f); lineTo(w * 0.55f, 0f); lineTo(w * 0.48f, h * 0.45f); lineTo(w * 0.63f, h * 0.45f); close() }
        drawPath(left, ribbon)
        drawPath(right, ribbon)
        val c = Offset(w / 2f, h * 0.64f)
        val r = h * 0.34f
        if (earned) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), color, color.copy(alpha = 0.7f)), c, r), r, c)
            drawPath(hexPath(c.x, c.y, r * 0.55f), Color.White.copy(alpha = 0.85f), style = Stroke(width = 2f))
        } else {
            drawCircle(dim, r, c, style = Stroke(width = 2f))
        }
    }
}
