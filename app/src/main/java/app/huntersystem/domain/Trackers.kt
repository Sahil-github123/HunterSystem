package app.huntersystem.domain

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** A quick-pick food. [proteinG] is per one [unit] (e.g. per glass, per plate) and the user can override it. */
@Serializable
data class Food(
    val id: String,
    val name: String,
    val unit: String,
    val proteinG: Double,
    val custom: Boolean = false,
)

@Serializable
data class FoodLibraryFile(val version: Int, val source: String, val foods: List<Food>)

/** Daily targets. All constants are here so the About text and the maths always agree. */
object Targets {
    /** g protein per kg body weight per day. ISSN: 1.4–2.0 g/kg for people who exercise. */
    const val PROTEIN_G_PER_KG_BUILD_MUSCLE = 1.6
    const val PROTEIN_G_PER_KG_LOSE_WEIGHT = 1.8

    /** Drinks per day: roughly 80% of EFSA's total-water adequate intake (2.5 L men, 2.0 L women); food supplies the rest. */
    const val WATER_BASE_ML_MALE = 2000
    const val WATER_BASE_ML_FEMALE = 1600
    const val WATER_WORKOUT_EXTRA_ML = 500

    const val GLASS_ML = 250
    const val BOTTLE_ML = 500

    fun proteinPerKg(goal: Goal): Double = when (goal) {
        Goal.BUILD_MUSCLE -> PROTEIN_G_PER_KG_BUILD_MUSCLE
        Goal.LOSE_WEIGHT -> PROTEIN_G_PER_KG_LOSE_WEIGHT
    }

    /** Automatic protein target rounded to the nearest 5 g, unless the user set their own (override > 0). */
    fun proteinG(profile: Profile, overrideG: Int = 0): Int =
        if (overrideG > 0) overrideG else ((profile.weightKg * proteinPerKg(profile.goal)) / 5.0).roundToInt() * 5

    fun waterMl(profile: Profile, workedOut: Boolean, overrideMl: Int = 0): Int {
        val base = if (overrideMl > 0) overrideMl else if (profile.sex == Sex.MALE) WATER_BASE_ML_MALE else WATER_BASE_ML_FEMALE
        return base + if (workedOut) WATER_WORKOUT_EXTRA_ML else 0
    }

    fun proteinText(profile: Profile, overrideG: Int): String {
        val perKg = proteinPerKg(profile.goal)
        val auto = proteinG(profile)
        return """
            Daily protein target = body weight × g per kg, rounded to 5 g.

            • Build muscle: $PROTEIN_G_PER_KG_BUILD_MUSCLE g/kg. Lose weight: $PROTEIN_G_PER_KG_LOSE_WEIGHT g/kg (a little higher helps keep muscle while in a calorie deficit).
            • You: ${profile.weightKg.roundToInt()} kg × $perKg = $auto g.${if (overrideG > 0) "\n• You set your own target: $overrideG g." else ""}

            Sources: International Society of Sports Nutrition position stand (Jäger et al., 2017): 1.4–2.0 g/kg/day for people who exercise; Morton et al. (2018) meta-analysis: gains level off around 1.6 g/kg/day.

            Food protein values are approximate defaults (USDA FoodData Central, Indian Food Composition Tables 2017, typical labels). Tap the pencil on a food to set your own.
        """.trimIndent()
    }

    fun waterText(profile: Profile, overrideMl: Int): String = """
        Daily water target (drinks only):
        • Base: ${if (overrideMl > 0) "$overrideMl ml (your own)" else if (profile.sex == Sex.MALE) "$WATER_BASE_ML_MALE ml" else "$WATER_BASE_ML_FEMALE ml"}
        • +$WATER_WORKOUT_EXTRA_ML ml on days you log a workout, to replace sweat.

        Source: EFSA (2010) adequate intake for total water is 2.5 L/day for men and 2.0 L/day for women, about 20% of which usually comes from food. Drink more in hot weather or long sessions. Quick buttons: glass = $GLASS_ML ml, bottle = $BOTTLE_ML ml.
    """.trimIndent()
}

enum class Rating(val label: String) { GOOD("Good"), FAIR("Fair"), POOR("Poor") }

data class SleepResult(
    val durationMin: Int,
    /** Minutes after midnight of the halfway point of the sleep. */
    val midpointMin: Int,
    val durationRating: Rating,
    val timingRating: Rating,
    val overall: Rating,
    val tip: String,
)

/**
 * Sleep quality from duration and timing. Overall = the worse of the two.
 * Duration: 7–9 h good, 6–7 h or 9–10 h fair, otherwise poor (AASM/SRS and National Sleep Foundation guidance).
 * Timing: midpoint 00:00–05:00 good (night-time sleep); 22:00–00:00 or 05:00–07:00 fair; otherwise poor (heavily shifted or daytime).
 * The timing windows are this app's rule of thumb, not a clinical standard.
 */
object SleepRules {
    const val GOOD_MIN_H = 7
    const val GOOD_MAX_H = 9
    const val FAIR_MIN_H = 6
    const val FAIR_MAX_H = 10
    const val GOOD_MID_START = 0          // 00:00
    const val GOOD_MID_END = 5 * 60       // 05:00
    const val FAIR_LATE_END = 7 * 60      // 07:00
    const val FAIR_EARLY_START = 22 * 60  // 22:00

    /** [bedMin] and [wakeMin] are minutes after midnight; sleep may cross midnight. */
    fun rate(bedMin: Int, wakeMin: Int): SleepResult {
        val wake = if (wakeMin <= bedMin) wakeMin + 1440 else wakeMin
        val duration = wake - bedMin
        val midpoint = (bedMin + duration / 2) % 1440
        val h = duration / 60.0
        val d = when {
            h >= GOOD_MIN_H && h <= GOOD_MAX_H -> Rating.GOOD
            h >= FAIR_MIN_H && h <= FAIR_MAX_H -> Rating.FAIR
            else -> Rating.POOR
        }
        val t = when (midpoint) {
            in GOOD_MID_START..GOOD_MID_END -> Rating.GOOD
            in GOOD_MID_END..FAIR_LATE_END -> Rating.FAIR
            in FAIR_EARLY_START until 1440 -> Rating.FAIR
            else -> Rating.POOR
        }
        val overall = if (d.ordinal >= t.ordinal) d else t
        val tip = when {
            d == Rating.POOR && h < FAIR_MIN_H -> "Short sleep. Aim for 7–9 hours; a fixed bedtime is the easiest lever."
            h < GOOD_MIN_H -> "A bit short. Try going to bed 30 minutes earlier."
            h > FAIR_MAX_H -> "Very long sleep. If this is often, it can be a sign of poor sleep quality; mention it to a doctor."
            h > GOOD_MAX_H -> "A little long. Fine after hard training; if it's often, check how rested you feel."
            t == Rating.POOR -> "Mostly daytime sleep. If you can, keep your main sleep at night, e.g. 11 PM–7 AM."
            t == Rating.FAIR && midpoint >= FAIR_EARLY_START -> "Early schedule. Fine if it's consistent."
            t == Rating.FAIR -> "Late schedule. Shift bedtime earlier by 15–30 min every few days and get morning daylight."
            else -> "Great. Keep bed and wake times consistent, even on weekends."
        }
        return SleepResult(duration, midpoint, d, t, overall, tip)
    }

    fun methodText(): String = """
        Sleep is rated on duration and timing; the overall rating is the worse of the two.

        Duration: $GOOD_MIN_H–$GOOD_MAX_H h good · $FAIR_MIN_H–$GOOD_MIN_H h or $GOOD_MAX_H–$FAIR_MAX_H h fair · otherwise poor.
        Timing (halfway point of your sleep): 00:00–05:00 good · 22:00–00:00 or 05:00–07:00 fair · otherwise poor.

        Example: 1:00 AM → 8:00 AM is 7 h with a 4:30 AM midpoint, so Good.

        Sources: adults need 7 h or more (AASM/SRS consensus, Watson et al., 2015); 7–9 h recommended for ages 18–64 (National Sleep Foundation, Hirshkowitz et al., 2015). The timing windows are this app's rule of thumb based on normal night-time body-clock timing, not a medical standard.
    """.trimIndent()
}
