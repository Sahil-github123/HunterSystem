package app.huntersystem.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.huntersystem.domain.Badge
import app.huntersystem.domain.BadgeStats
import app.huntersystem.domain.Badges
import app.huntersystem.domain.DayFacts
import app.huntersystem.domain.Profile
import app.huntersystem.domain.RankInfo
import app.huntersystem.domain.Ranks
import app.huntersystem.domain.Rating
import app.huntersystem.domain.Rival
import app.huntersystem.domain.Rivals
import app.huntersystem.domain.ScoreBreakdown
import app.huntersystem.domain.Scoring
import app.huntersystem.domain.SleepRules
import app.huntersystem.domain.SystemEvent
import app.huntersystem.domain.Targets
import app.huntersystem.domain.TrackerFlags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId

data class BoardRow(
    val id: String,
    val name: String,
    val subtitle: String,
    val color: String,
    val xp: Int,
    val rank: RankInfo,
    val isMe: Boolean,
    val rival: Rival?,
    /** Weeks until you pass them at current paces; 0 if you're ahead; null if you're not gaining. */
    val catchWeeks: Int?,
)

data class RankState(
    val profile: Profile,
    val me: RankInfo,
    val score: ScoreBreakdown,
    val board: List<BoardRow>,
    val badges: List<Badge>,
    val events: List<SystemEvent>,
    val flags: TrackerFlags,
    val avatarVersion: Int,
)

class RankRepository(
    private val context: Context,
    private val dao: RankDao,
    private val trackerDao: TrackerDao,
    private val trackers: TrackerRepository,
) {
    private val avatarFile = File(context.filesDir, "avatar.jpg")
    private val avatarVersion = MutableStateFlow(if (avatarFile.exists()) 1 else 0)
    private val loadLock = Mutex()
    private var roster: List<Rival>? = null

    private suspend fun builtInRivals(): List<Rival> = loadLock.withLock {
        roster ?: withContext(Dispatchers.IO) {
            Rivals.parse(context.assets.open("rivals.json").bufferedReader().use { it.readText() }).rivals
        }.also { roster = it }
    }

    private val customRivals: Flow<List<Rival>> = dao.observeCustomRivals().map { list ->
        list.map { Rival(id = "custom_${it.id}", name = it.name, series = "Custom rival", color = it.color, startXp = it.startXp, xpPerWeek = it.xpPerWeek, custom = true) }
    }

    private val rivals: Flow<List<Rival>> = combine(flow { emit(builtInRivals()) }, customRivals) { a, b -> a + b }

    private data class Logs(val workouts: List<DayWorkouts>, val protein: List<DayAmount>, val water: List<DayAmount>, val sleep: List<SleepLogEntity>, val archived: Int)

    private val logs: Flow<Logs> = combine(
        dao.observeWorkoutsByDay(), trackerDao.observeProteinByDay(), trackerDao.observeWaterByDay(), dao.observeAllSleep(), dao.observeArchivedXp(),
    ) { w, p, wa, s, a -> Logs(w, p, wa, s, a) }

    private data class Setup(val targets: TargetSettings, val startedAt: Long, val meta: Map<String, String>, val avatar: Int)

    private val setup: Flow<Setup?> = combine(trackers.targets, dao.observeMeta(), avatarVersion) { t, metaList, av ->
        val meta = metaList.associate { it.key to it.value }
        t?.let { Setup(it, meta[KEY_STARTED]?.toLongOrNull() ?: 0L, meta, av) }
    }

    val state: Flow<RankState?> = combine(logs, rivals, setup) { l, r, s -> if (s == null) null else compute(l, r, s) }

    private fun compute(l: Logs, roster: List<Rival>, s: Setup): RankState {
        val p = s.targets.profile
        val today = WorkoutRepository.today()
        val flags = TrackerFlags(p.trackProtein, p.trackWater, p.trackSleep)
        val proteinTarget = Targets.proteinG(p, s.targets.proteinOverrideG)
        val waterTarget = { worked: Boolean -> Targets.waterMl(p, worked, s.targets.waterOverrideMl) }

        val w = l.workouts.associateBy { it.epochDay }
        val pr = l.protein.associate { it.epochDay to it.amount }
        val wa = l.water.associate { it.epochDay to it.amount.toInt() }
        val sl = l.sleep.groupBy { it.epochDay }.mapValues { (_, v) -> v.last().let { SleepRules.rate(it.bedMin, it.wakeMin).overall } }
        val days = (w.keys + pr.keys + wa.keys + sl.keys).map { d ->
            DayFacts(d, w[d]?.workouts ?: 0, w[d]?.kcal ?: 0.0, pr[d] ?: 0.0, wa[d] ?: 0, sl[d])
        }
        val score = Scoring.score(days, today, flags, p.sessionsPerWeekTarget, proteinTarget, waterTarget, l.archived)
        val me = Ranks.of(score.total)

        // Rivals run from the day you started (first opened Hunter Rank, or your first workout if earlier).
        val firstDay = listOfNotNull(days.minOfOrNull { it.epochDay }, s.startedAt.takeIf { it > 0 }?.let { epochDayOf(it) }).minOrNull() ?: today
        val elapsed = today - firstDay
        val rivalRows = roster.map { r ->
            val xp = Rivals.xpAt(r, elapsed)
            BoardRow(r.id, r.name, r.series, r.color, xp, Ranks.of(xp), false, r, Rivals.weeksToCatch(score.total, score.pacePerWeek, xp, r.xpPerWeek))
        }
        val meRow = BoardRow(ME, p.displayName, "You · ${me.tier.title}", "#8B5CF6", score.total, me, true, null, null)
        val board = (rivalRows + meRow).sortedWith(compareByDescending<BoardRow> { it.xp }.thenByDescending { it.isMe })

        val ahead = rivalRows.filter { it.xp >= score.total }.map { it.id }.toSet()
        val passed = rivalRows.count { it.xp < score.total && it.rival!!.startXp > 0 }
        val badges = Badges.all(
            BadgeStats(
                workouts = l.workouts.sumOf { it.workouts },
                bestDayStreak = bestStreak(w.keys),
                bestWeekStreak = score.bestWeekStreak,
                totalKcal = l.workouts.sumOf { it.kcal },
                proteinGoalDays = pr.count { proteinTarget > 0 && it.value >= proteinTarget },
                waterGoalDays = wa.count { (d, ml) -> ml >= waterTarget(d in w) },
                goodSleepNights = sl.count { it.value == Rating.GOOD },
                rivalsPassed = passed,
                on = flags,
            )
        )
        return RankState(p, me, score, board, badges, events(s.meta, me, ahead, roster), flags, s.avatar)
    }

    /** Compares with what you last saw. Nothing is announced until a first "seen" snapshot exists. */
    private fun events(meta: Map<String, String>, me: RankInfo, ahead: Set<String>, roster: List<Rival>): List<SystemEvent> {
        val seenRank = meta[KEY_SEEN_RANK] ?: return emptyList()
        val seenAhead = meta[KEY_SEEN_AHEAD]?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: return emptyList()
        val byId = roster.associateBy { it.id }
        val out = mutableListOf<SystemEvent>()
        val seenXp = meta[KEY_SEEN_XP]?.toIntOrNull() ?: 0
        if (Ranks.of(seenXp).label != me.label && me.xp > seenXp) out += SystemEvent.RankUp(seenRank, me)
        (seenAhead - ahead).mapNotNull { byId[it] }.forEach { out += SystemEvent.Passed(it) }
        (ahead - seenAhead).mapNotNull { byId[it] }.forEach { out += SystemEvent.PassedBy(it) }
        return out
    }

    /** Remember the current rank and who's ahead, so only new changes are announced next time. */
    suspend fun markSeen() {
        val st = state.first() ?: return
        val ahead = st.board.filter { !it.isMe && it.xp >= st.score.total }.joinToString(",") { it.id }
        val items = mutableListOf(
            MetaEntity(KEY_SEEN_RANK, st.me.label),
            MetaEntity(KEY_SEEN_XP, st.score.total.toString()),
            MetaEntity(KEY_SEEN_AHEAD, ahead),
        )
        dao.putMeta(items)
    }

    /** First run: start the rivals' clock and take the first snapshot without announcing anything. */
    suspend fun initIfNeeded() {
        val meta = dao.observeMeta().first().associate { it.key to it.value }
        if (meta[KEY_STARTED] == null) dao.putMeta(listOf(MetaEntity(KEY_STARTED, System.currentTimeMillis().toString())))
        if (meta[KEY_SEEN_AHEAD] == null) markSeen()
    }

    suspend fun addRival(name: String, startXp: Int, xpPerWeek: Int, color: String) {
        dao.insertCustomRival(CustomRivalEntity(name = name.trim(), startXp = startXp.coerceAtLeast(0), xpPerWeek = xpPerWeek.coerceAtLeast(0), color = color, createdAt = System.currentTimeMillis()))
        markSeen()
    }

    suspend fun deleteRival(rivalId: String) {
        rivalId.removePrefix("custom_").toLongOrNull()?.let { dao.deleteCustomRival(it) }
        markSeen()
    }

    // ---------------------------------------------------------------- avatar

    fun avatarPath(): File? = avatarFile.takeIf { it.exists() }

    /** Copies a gallery image into the app, shrunk to 256 px, so the original can be deleted or moved. */
    suspend fun setAvatar(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        if (largest <= 0) return@withContext false
        var sample = 1
        while (largest / (sample * 2) >= AVATAR_PX) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@withContext false
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, AVATAR_PX, AVATAR_PX, true)
        avatarFile.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        avatarVersion.value++
        true
    }

    fun removeAvatar() {
        avatarFile.delete()
        avatarVersion.value++
    }

    companion object {
        const val ME = "me"
        const val AVATAR_PX = 256
        private const val KEY_STARTED = "rank_started_at"
        private const val KEY_SEEN_RANK = "rank_seen_label"
        private const val KEY_SEEN_XP = "rank_seen_xp"
        private const val KEY_SEEN_AHEAD = "rank_seen_ahead"

        private fun epochDayOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

        private fun bestStreak(days: Set<Long>): Int {
            var best = 0
            for (d in days) if ((d - 1) !in days) {
                var n = 0
                while ((d + n) in days) n++
                best = maxOf(best, n)
            }
            return best
        }
    }
}
