package app.huntersystem.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

enum class ReminderKind(val label: String, val about: String) {
    WORKOUT("Workout", "On planned training and sport days, if you haven't trained yet."),
    WATER("Water", "Through the day, until you reach your water target."),
    PROTEIN("Protein", "In the evening, if you're short of your protein target."),
    SLEEP("Log sleep", "In the morning, if last night isn't logged yet."),
    WEIGH_IN("Weigh-in", "Once a week, if you haven't logged your weight that day."),
}

/** All reminder settings. Times are minutes after midnight. Everything starts switched off. */
@Serializable
data class ReminderSettings(
    val workout: Boolean = false,
    val workoutMin: Int = 18 * 60,
    val water: Boolean = false,
    val waterStartMin: Int = 9 * 60,
    val waterEndMin: Int = 21 * 60,
    val waterEveryMin: Int = 120,
    val protein: Boolean = false,
    val proteinMin: Int = 20 * 60,
    val sleep: Boolean = false,
    val sleepMin: Int = 9 * 60,
    val weighIn: Boolean = false,
    val weighInMin: Int = 8 * 60,
    /** ISO day of week, 1 = Monday. */
    val weighInDay: Int = 1,
) {
    fun isOn(k: ReminderKind): Boolean = when (k) {
        ReminderKind.WORKOUT -> workout
        ReminderKind.WATER -> water
        ReminderKind.PROTEIN -> protein
        ReminderKind.SLEEP -> sleep
        ReminderKind.WEIGH_IN -> weighIn
    }

    val anyOn: Boolean get() = ReminderKind.entries.any { isOn(it) }

    fun with(k: ReminderKind, on: Boolean): ReminderSettings = when (k) {
        ReminderKind.WORKOUT -> copy(workout = on)
        ReminderKind.WATER -> copy(water = on)
        ReminderKind.PROTEIN -> copy(protein = on)
        ReminderKind.SLEEP -> copy(sleep = on)
        ReminderKind.WEIGH_IN -> copy(weighIn = on)
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        val WATER_INTERVALS = listOf(60, 90, 120, 180)
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(text: String?): ReminderSettings =
            text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: ReminderSettings()
    }
}

object ReminderSchedule {
    private fun at(date: LocalDate, minutes: Int): LocalDateTime = date.atTime(LocalTime.of(minutes / 60 % 24, minutes % 60))

    /** Next daily time strictly after [now]. */
    private fun daily(minutes: Int, now: LocalDateTime): LocalDateTime =
        at(now.toLocalDate(), minutes).let { if (it.isAfter(now)) it else at(now.toLocalDate().plusDays(1), minutes) }

    /** When this reminder should next go off after [now], or null when it's switched off. */
    fun next(k: ReminderKind, s: ReminderSettings, now: LocalDateTime): LocalDateTime? {
        if (!s.isOn(k)) return null
        return when (k) {
            ReminderKind.WORKOUT -> daily(s.workoutMin, now)
            ReminderKind.PROTEIN -> daily(s.proteinMin, now)
            ReminderKind.SLEEP -> daily(s.sleepMin, now)
            ReminderKind.WEIGH_IN -> {
                val day = DayOfWeek.of(s.weighInDay.coerceIn(1, 7))
                val thisWeek = at(now.toLocalDate().with(TemporalAdjusters.nextOrSame(day)), s.weighInMin)
                if (thisWeek.isAfter(now)) thisWeek else at(now.toLocalDate().with(TemporalAdjusters.next(day)), s.weighInMin)
            }
            ReminderKind.WATER -> {
                val every = s.waterEveryMin.coerceAtLeast(30)
                val end = maxOf(s.waterEndMin, s.waterStartMin)
                val today = now.toLocalDate()
                val slot = generateSequence(s.waterStartMin) { it + every }.takeWhile { it <= end }
                    .map { at(today, it) }.firstOrNull { it.isAfter(now) }
                slot ?: at(today.plusDays(1), s.waterStartMin)
            }
        }
    }

    fun clock(minutes: Int): String = "%02d:%02d".format(minutes / 60 % 24, minutes % 60)

    /** "Every 2 h, 09:00–21:00" */
    fun waterText(s: ReminderSettings): String {
        val every = if (s.waterEveryMin % 60 == 0) "${s.waterEveryMin / 60} h" else "${s.waterEveryMin / 60}.${s.waterEveryMin % 60 * 10 / 60} h"
        return "Every $every, ${clock(s.waterStartMin)}–${clock(s.waterEndMin)}"
    }
}
