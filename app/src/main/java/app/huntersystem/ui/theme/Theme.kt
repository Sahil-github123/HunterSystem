package app.huntersystem.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The two palettes. Accents are darker in [Light] so they stay readable on white. */
private class Palette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val systemBlue: Color,
    val monarchViolet: Color,
    val success: Color,
    val warning: Color,
    val water: Color,
    val danger: Color,
    val text: Color,
    val textMuted: Color,
    val cardio: Color,
)

private val Dark = Palette(
    background = Color(0xFF0B0E14),
    surface = Color(0xFF121826),
    surfaceHigh = Color(0xFF1A2233),
    surfaceHighest = Color(0xFF222C40),
    outline = Color(0xFF2A3550),
    systemBlue = Color(0xFF3EA6FF),
    monarchViolet = Color(0xFF8B5CF6),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    water = Color(0xFF22D3EE),
    danger = Color(0xFFF87171),
    text = Color(0xFFE6EDF7),
    textMuted = Color(0xFF93A1B8),
    cardio = Color(0xFFF59E0B),
)

private val Light = Palette(
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEDF0F6),
    surfaceHighest = Color(0xFFE2E7F0),
    outline = Color(0xFFC5CDDB),
    systemBlue = Color(0xFF0A66C2),
    monarchViolet = Color(0xFF6D3FE0),
    success = Color(0xFF0F8A5F),
    warning = Color(0xFF9A6400),
    water = Color(0xFF0B7E99),
    danger = Color(0xFFC62828),
    text = Color(0xFF111827),
    textMuted = Color(0xFF566174),
    cardio = Color(0xFFB45309),
)

/**
 * App colours. They follow the current theme: [HunterTheme] sets [light], and because it's Compose state,
 * every screen reading these redraws when the theme changes.
 */
object HunterColors {
    var light by mutableStateOf(false)
        internal set

    private val p: Palette get() = if (light) Light else Dark

    val Background: Color get() = p.background
    val Surface: Color get() = p.surface
    val SurfaceHigh: Color get() = p.surfaceHigh
    val SurfaceHighest: Color get() = p.surfaceHighest
    val Outline: Color get() = p.outline
    val SystemBlue: Color get() = p.systemBlue
    val MonarchViolet: Color get() = p.monarchViolet
    val Success: Color get() = p.success
    val Warning: Color get() = p.warning
    val Water: Color get() = p.water
    val Danger: Color get() = p.danger
    val Text: Color get() = p.text
    val TextMuted: Color get() = p.textMuted

    /** Per-section badge colours in the exercise library. */
    val Bodyweight: Color get() = p.success
    val Gym: Color get() = p.systemBlue
    val Cardio: Color get() = p.cardio
}

private val darkScheme = darkColorScheme(
    primary = Dark.systemBlue,
    onPrimary = Color(0xFF00172B),
    primaryContainer = Color(0xFF0F2D4A),
    onPrimaryContainer = Color(0xFFCFE6FF),
    secondary = Dark.monarchViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2A1F4D),
    onSecondaryContainer = Color(0xFFE6DDFF),
    tertiary = Dark.success,
    onTertiary = Color(0xFF00241A),
    background = Dark.background,
    onBackground = Dark.text,
    surface = Dark.background,
    onSurface = Dark.text,
    surfaceVariant = Dark.surfaceHigh,
    onSurfaceVariant = Dark.textMuted,
    surfaceContainerLowest = Dark.background,
    surfaceContainerLow = Color(0xFF0F141D),
    surfaceContainer = Dark.surface,
    surfaceContainerHigh = Dark.surfaceHigh,
    surfaceContainerHighest = Dark.surfaceHighest,
    outline = Dark.outline,
    outlineVariant = Color(0xFF1F2940),
    error = Dark.danger,
    onError = Color(0xFF3B0A0A),
)

private val lightScheme = lightColorScheme(
    primary = Light.systemBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FB),
    onPrimaryContainer = Color(0xFF00274D),
    secondary = Light.monarchViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E1FF),
    onSecondaryContainer = Color(0xFF24104F),
    tertiary = Light.success,
    onTertiary = Color.White,
    background = Light.background,
    onBackground = Light.text,
    surface = Light.background,
    onSurface = Light.text,
    surfaceVariant = Light.surfaceHigh,
    onSurfaceVariant = Light.textMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFC),
    surfaceContainer = Light.surface,
    surfaceContainerHigh = Light.surfaceHigh,
    surfaceContainerHighest = Light.surfaceHighest,
    outline = Light.outline,
    outlineVariant = Color(0xFFDDE2EA),
    error = Light.danger,
    onError = Color.White,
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
fun HunterTheme(light: Boolean = false, content: @Composable () -> Unit) {
    if (HunterColors.light != light) HunterColors.light = light
    MaterialTheme(colorScheme = if (light) lightScheme else darkScheme, typography = typography, content = content)
}
