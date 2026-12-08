package app.huntersystem.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HunterColors {
    val Background = Color(0xFF0B0E14)
    val Surface = Color(0xFF121826)
    val SurfaceHigh = Color(0xFF1A2233)
    val SurfaceHighest = Color(0xFF222C40)
    val Outline = Color(0xFF2A3550)
    val SystemBlue = Color(0xFF3EA6FF)
    val MonarchViolet = Color(0xFF8B5CF6)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Water = Color(0xFF22D3EE)
    val Danger = Color(0xFFF87171)
    val Text = Color(0xFFE6EDF7)
    val TextMuted = Color(0xFF93A1B8)

    /** Per-section badge colours in the exercise library. */
    val Bodyweight = Color(0xFF34D399)
    val Gym = Color(0xFF3EA6FF)
    val Cardio = Color(0xFFF59E0B)
}

private val scheme = darkColorScheme(
    primary = HunterColors.SystemBlue,
    onPrimary = Color(0xFF00172B),
    primaryContainer = Color(0xFF0F2D4A),
    onPrimaryContainer = Color(0xFFCFE6FF),
    secondary = HunterColors.MonarchViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2A1F4D),
    onSecondaryContainer = Color(0xFFE6DDFF),
    tertiary = HunterColors.Success,
    onTertiary = Color(0xFF00241A),
    background = HunterColors.Background,
    onBackground = HunterColors.Text,
    surface = HunterColors.Background,
    onSurface = HunterColors.Text,
    surfaceVariant = HunterColors.SurfaceHigh,
    onSurfaceVariant = HunterColors.TextMuted,
    surfaceContainerLowest = HunterColors.Background,
    surfaceContainerLow = Color(0xFF0F141D),
    surfaceContainer = HunterColors.Surface,
    surfaceContainerHigh = HunterColors.SurfaceHigh,
    surfaceContainerHighest = HunterColors.SurfaceHighest,
    outline = HunterColors.Outline,
    outlineVariant = Color(0xFF1F2940),
    error = HunterColors.Danger,
    onError = Color(0xFF3B0A0A),
)

private val base = Typography()

private val typography = base.copy(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

/** Style for "[ SYSTEM ]" window labels. Phase 5 may swap in a display font. */
val SystemLabelStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    fontSize = 12.sp,
    letterSpacing = 2.sp,
)

@Composable
fun HunterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
