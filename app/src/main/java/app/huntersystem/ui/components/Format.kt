package app.huntersystem.ui.components

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Fmt {
    /** 40.0 -> "40", 42.5 -> "42.5" */
    fun num(v: Double): String =
        if (abs(v - v.roundToInt()) < 0.001) v.roundToInt().toString()
        else String.format(Locale.US, "%.1f", v)

    fun kcal(v: Double): String = v.roundToInt().toString()

    fun km(v: Double): String = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    /** 45 -> "45 s", 1500 -> "25 min", 4500 -> "1 h 15 min" */
    fun duration(sec: Int): String = when {
        sec < 60 -> "$sec s"
        sec < 3600 -> "${(sec / 60.0).roundToInt()} min"
        else -> "${sec / 3600} h ${(sec % 3600) / 60} min"
    }

    /** Running clock for the active session, e.g. 12:05 or 1:02:09. */
    fun clock(totalSec: Long): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }

    private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    private val dayTimeFormat = DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a", Locale.getDefault())
    private val longDayFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())

    fun day(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dayFormat)
    fun dayTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dayTimeFormat)
    fun longToday(): String = java.time.LocalDate.now().format(longDayFormat)
}
