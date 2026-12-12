package app.huntersystem.domain

/**
 * How much of a finished workout was cleared. [planned] is how many sets the workout held when you finished
 * (ticked or not, warm-up and cool-down routines excluded); [done] is how many were ticked.
 * Workouts saved before v1.2.0 have planned = 0 and count as cleared.
 */
data class SessionSets(val planned: Int, val done: Int) {
    val cleared: Boolean get() = planned == 0 || done >= planned
}

/** A day's quest result: cleared, or partly done with a count of sets. */
data class QuestProgress(val done: Int, val planned: Int, val cleared: Boolean)

object Quest {
    /**
     * A day's quest is cleared when any one workout that day was fully cleared, or when the sets ticked
     * across the day's workouts reach the biggest workout's total (so finishing the rest later still counts).
     * Returns null when nothing was finished that day.
     */
    fun progress(sessions: List<SessionSets>): QuestProgress? {
        if (sessions.isEmpty()) return null
        val done = sessions.sumOf { it.done }
        val planned = sessions.maxOf { it.planned }
        val cleared = sessions.any { it.cleared } || done >= planned
        return QuestProgress(done, planned, cleared)
    }

    /** Quest results per day, from (day, sets) rows of finished workouts. */
    fun byDay(rows: List<Pair<Long, SessionSets>>): Map<Long, QuestProgress> =
        rows.groupBy({ it.first }, { it.second }).mapNotNull { (day, s) -> progress(s)?.let { day to it } }.toMap()
}
